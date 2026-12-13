package edu.cit.dingding.tabletap;

import com.jayway.jsonpath.JsonPath;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.payment.service.CheckoutSession;
import edu.cit.dingding.tabletap.payment.service.XenditPaymentGateway;
import edu.cit.dingding.tabletap.payment.service.XenditPaymentSession;
import edu.cit.dingding.tabletap.notification.service.ResendClient;
import edu.cit.dingding.tabletap.restaurant.model.Restaurant;
import edu.cit.dingding.tabletap.restaurant.repository.RestaurantRepository;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import edu.cit.dingding.tabletap.auth.service.TokenService;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.payment.enabled=true",
        "xendit.secret-key=test-xendit-key",
        "xendit.callback-token=test-callback-token",
        "app.resend.api-key=test-resend-key"
})
@AutoConfigureMockMvc
class PaymentIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private TokenService tokens;
    @Autowired private FloorPlanRepository plans;
    @Autowired private RestaurantTableRepository tables;
    @Autowired private PaymentRepository payments;
    @Autowired private ReservationRepository reservations;
    @Autowired private RestaurantRepository restaurants;
    @MockitoBean private XenditPaymentGateway gateway;
    @MockitoBean private ResendClient resend;
    private String token;
    private UUID tableId;
    private String restaurantName;
    private String tableNumber;

    @BeforeEach
    void setup() {
        String suffix = UUID.randomUUID().toString();
        var diner = users.registerDiner("Payment Test", "payment-" + suffix + "@example.com", "1234567", "password123");
        token = tokens.createToken(diner);
        Restaurant restaurant = new Restaurant();
        restaurant.setOwner(diner);
        restaurantName = "Payment Restaurant " + suffix;
        restaurant.setName(restaurantName);
        restaurant.setAddress("Payment Test Address");
        restaurant = restaurants.save(restaurant);
        FloorPlan plan = new FloorPlan();
        plan.setName("Payment floor " + suffix);
        plan.setRestaurant(restaurant);
        plans.save(plan);
        RestaurantTable table = new RestaurantTable();
        table.setFloorPlan(plan);
        tableNumber = "P-" + suffix.substring(0, 5);
        table.setTableNumber(tableNumber);
        table.setCapacity(4);
        tables.save(table);
        tableId = table.getTableId();
        when(gateway.createCheckout(any(), any())).thenReturn(new CheckoutSession("ps_test", "https://checkout.example/test"));
    }

    @Test
    void bookingReturnsHostedCheckoutAndPersistsPendingPayment() throws Exception {
        var payment = book(true);
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertEquals("ps_test", payment.getGatewayReference());
        assertEquals("https://checkout.example/test", payment.getCheckoutUrl());
    }

    @Test
    void paymentReturnRedirectsToPublicFrontendResultForSuccessAndFailure() throws Exception {
        mvc.perform(get("/api/payments/return").param("status", "success"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        "http://localhost:5173/payment/result?status=success"));
        mvc.perform(get("/api/payments/return").param("status", "failed"))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        "http://localhost:5173/payment/result?status=failed"));
    }

    @Test
    void webhookRejectsMissingAndWrongTokensWithoutChangingPayment() throws Exception {
        Payment payment = book(true);
        String payload = sessionWebhook("payment_session.completed", "COMPLETED", payment, "500.00");

        mvc.perform(post("/api/payments/webhook").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/payments/webhook").header("x-callback-token", "wrong-token")
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isUnauthorized());
        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void validCompletionMarksPaidAndOutOfOrderExpiryCannotDowngradeIt() throws Exception {
        Payment payment = book(true);
        String completed = sessionWebhook("payment_session.completed", "COMPLETED", payment, "500.00");

        mvc.perform(webhook(completed)).andExpect(status().isOk());
        Payment paid = payments.findById(payment.getPaymentId()).orElseThrow();
        assertEquals(PaymentStatus.PAID, paid.getStatus());
        assertNotNull(paid.getPaidAt());
        assertEquals(Boolean.TRUE, reservations.findById(payment.getReservation().getReservationId())
                .orElseThrow().getOwnerAccepted());

        mvc.perform(webhook(sessionWebhook("payment_session.expired", "EXPIRED", payment, "500.00")))
                .andExpect(status().isOk());
        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void settledWebhookIsIdempotentAndConfirmsReservation() throws Exception {
        Payment payment = book(true);
        String settled = sessionWebhook("payment.settled", "SETTLED", payment, "500.00");

        mvc.perform(webhook(settled)).andExpect(status().isOk());
        var firstPaidAt = payments.findById(payment.getPaymentId()).orElseThrow().getPaidAt();
        mvc.perform(webhook(settled)).andExpect(status().isOk());

        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
        assertEquals(firstPaidAt, payments.findById(payment.getPaymentId()).orElseThrow().getPaidAt());
        assertEquals(Boolean.TRUE, reservations.findById(payment.getReservation().getReservationId())
                .orElseThrow().getOwnerAccepted());
    }

    @Test
    void returnFallbackFetchesSessionStatusAndRedirectsUsingVerifiedResult() throws Exception {
        Payment payment = book(true);
        when(gateway.fetchPaymentSession("ps_test")).thenReturn(new XenditPaymentSession(
                payment.getPaymentId().toString(), "COMPLETED", "PHP", new BigDecimal("500.00")));

        mvc.perform(get("/api/payments/return")
                        .param("status", "failed")
                        .param("reference_id", payment.getPaymentId().toString()))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        "http://localhost:5173/payment/result?status=success"));
        mvc.perform(webhook(sessionWebhook("payment_session.completed", "COMPLETED", payment, "500.00")))
                .andExpect(status().isOk());

        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
        assertEquals(Boolean.TRUE, reservations.findById(payment.getReservation().getReservationId())
                .orElseThrow().getOwnerAccepted());
        org.mockito.ArgumentCaptor<String> emailBody = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.Mockito.verify(resend, org.mockito.Mockito.times(1)).send(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq("Deposit received, your reservation is confirmed"), emailBody.capture());
        assertTrue(emailBody.getValue().contains(restaurantName));
        assertTrue(emailBody.getValue().contains(payment.getReservation().getReservationDate().toString()));
        assertTrue(emailBody.getValue().contains("18:00"));
        assertTrue(emailBody.getValue().contains(tableNumber));
        assertTrue(emailBody.getValue().contains("Guests: 2"));
    }

    @Test
    void resendFailureDoesNotUndoPaidStatus() throws Exception {
        Payment payment = book(true);
        org.mockito.Mockito.doThrow(HttpServerErrorException.create(
                        HttpStatus.BAD_GATEWAY, "Bad Gateway", HttpHeaders.EMPTY,
                        "{\"error\":\"Resend unavailable\"}".getBytes(StandardCharsets.UTF_8),
                        StandardCharsets.UTF_8))
                .when(resend).send(org.mockito.ArgumentMatchers.anyString(),
                        org.mockito.ArgumentMatchers.eq("Deposit received, your reservation is confirmed"),
                        org.mockito.ArgumentMatchers.anyString());

        mvc.perform(webhook(sessionWebhook("payment_session.completed", "COMPLETED", payment, "500.00")))
                .andExpect(status().isOk());

        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
        assertEquals(Boolean.TRUE, reservations.findById(payment.getReservation().getReservationId())
                .orElseThrow().getOwnerAccepted());
    }

    @Test
    void returnFallbackFailureStillRedirectsToFrontend() throws Exception {
        Payment payment = book(true);
        when(gateway.fetchPaymentSession("ps_test"))
                .thenThrow(new ResourceAccessException("network unavailable"));

        mvc.perform(get("/api/payments/return")
                        .param("status", "failed")
                        .param("reference_id", payment.getPaymentId().toString()))
                .andExpect(status().isFound())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        "http://localhost:5173/payment/result?status=failed"));

        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void expiryMarksPendingPaymentFailedAndDuplicateIsIdempotent() throws Exception {
        Payment payment = book(true);
        String expired = sessionWebhook("payment_session.expired", "EXPIRED", payment, "500.00");

        mvc.perform(webhook(expired)).andExpect(status().isOk());
        mvc.perform(webhook(expired)).andExpect(status().isOk());
        assertEquals(PaymentStatus.FAILED, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void wrongAmountAndUnknownCallbacksDoNotChangePaymentAndAreAcknowledged() throws Exception {
        Payment payment = book(true);
        mvc.perform(webhook(sessionWebhook("payment_session.completed", "COMPLETED", payment, "499.00")))
                .andExpect(status().isOk());
        mvc.perform(webhook("{\"event\":\"unrecognized.event\",\"data\":{\"reference_id\":\"unknown\"}}"))
                .andExpect(status().isOk());
        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void captureRequiresTheFullExpectedAmount() throws Exception {
        Payment payment = book(true);
        String partialCapture = "{\"event\":\"payment.capture\",\"data\":{\"reference_id\":\""
                + payment.getPaymentId() + "\",\"status\":\"SUCCEEDED\",\"currency\":\"PHP\","
                + "\"request_amount\":500.00,\"captures\":[{\"capture_amount\":499.00}]}}";
        mvc.perform(webhook(partialCapture)).andExpect(status().isOk());
        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());

        String fullCapture = partialCapture.replace("499.00", "500.00");
        mvc.perform(webhook(fullCapture)).andExpect(status().isOk());
        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void cancellingReservationDoesNotChangePaymentStatusAndHidesPaymentDetails() throws Exception {
        Payment payment = book(true);
        String reservationId = payment.getReservation().getReservationId().toString();

        mvc.perform(post("/api/reservations/" + reservationId + "/cancel")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/reservations/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].paymentStatus").value("NOT_REQUIRED"))
                .andExpect(jsonPath("$[0].paymentUrl").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void xenditNetworkFailureLeavesReservationAndPaymentPending() throws Exception {
        when(gateway.createCheckout(any(), any())).thenThrow(new ResourceAccessException("network unavailable"));

        Payment payment = book(false);

        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertTrue(reservations.findById(payment.getReservation().getReservationId()).isPresent());
    }

    @Test
    void xenditServerErrorLeavesReservationAndPaymentPending() throws Exception {
        when(gateway.createCheckout(any(), any())).thenThrow(HttpServerErrorException.create(
                HttpStatus.BAD_GATEWAY, "Bad Gateway", HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8));

        Payment payment = book(false);

        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertTrue(reservations.findById(payment.getReservation().getReservationId()).isPresent());
    }

    private Payment book(boolean hasCheckout) throws Exception {
        String body = "{\"date\":\"" + LocalDate.now().plusDays(5)
                + "\",\"time\":\"18:00\",\"partySize\":2,\"tableId\":\"" + tableId + "\"}";
        var result = mvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andReturn();
        if (hasCheckout) {
            org.junit.jupiter.api.Assertions.assertEquals("https://checkout.example/test",
                    JsonPath.read(result.getResponse().getContentAsString(), "$.paymentUrl"));
        } else {
            org.junit.jupiter.api.Assertions.assertNull(JsonPath.read(result.getResponse().getContentAsString(), "$.paymentUrl"));
            org.junit.jupiter.api.Assertions.assertTrue(JsonPath.read(result.getResponse().getContentAsString(), "$.paymentMessage")
                    .toString().contains("temporarily unavailable"));
        }
        String reservationId = JsonPath.read(result.getResponse().getContentAsString(), "$.reservationId");
        return payments.findByReservationReservationIdOrderByPaymentIdDesc(UUID.fromString(reservationId)).get(0);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder webhook(String payload) {
        return post("/api/payments/webhook")
                .header("x-callback-token", "test-callback-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload);
    }

    private String sessionWebhook(String event, String status, Payment payment, String amount) {
        return "{\"event\":\"" + event + "\",\"data\":{\"payment_session_id\":\"ps_test\","
                + "\"reference_id\":\"" + payment.getPaymentId() + "\",\"status\":\"" + status
                + "\",\"currency\":\"PHP\",\"amount\":" + amount + "}}";
    }
}
