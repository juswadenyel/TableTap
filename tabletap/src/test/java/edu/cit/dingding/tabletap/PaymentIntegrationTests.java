package edu.cit.dingding.tabletap;

import com.jayway.jsonpath.JsonPath;
import edu.cit.dingding.tabletap.auth.service.TokenService;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.service.ReservationService;
import edu.cit.dingding.tabletap.user.model.Role;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.payment.enabled=true",
        "app.payment.deposit-amount=500.00",
        "app.payment.success-url=https://tabletap.example/success",
        "app.payment.failure-url=https://tabletap.example/failure",
        "xendit.secret-key=test-xendit-key",
        "xendit.callback-token=test-callback-token",
        "app.resend.api-key="
})
@AutoConfigureMockMvc
@Import(PaymentIntegrationTests.MockHttpConfiguration.class)
class PaymentIntegrationTests {
    private static final String CALLBACK_TOKEN = "test-callback-token";
    private static final String SESSION_ID = "ps-661f87c614802d6c402cd82d";
    private static final String PAYMENT_URL = "https://checkout-staging.xendit.co/sessions/" + SESSION_ID;

    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private TokenService tokens;
    @Autowired private FloorPlanRepository plans;
    @Autowired private RestaurantTableRepository tables;
    @Autowired private ReservationRepository reservations;
    @Autowired private PaymentRepository payments;
    @Autowired private ReservationService reservationService;
    @Autowired private MockRestServiceServer mockServer;

    private String token;
    private UUID dinerId;
    private UUID tableId;

    @BeforeEach
    void setup() {
        mockServer.reset();
        String suffix = UUID.randomUUID().toString();
        var diner = users.registerDiner("Payment Test", "payment-" + suffix + "@example.com", "1234567", "password123");
        dinerId = diner.getUserId();
        token = tokens.createToken(diner);
        FloorPlan plan = new FloorPlan();
        plan.setName("Payment floor " + suffix);
        plans.save(plan);
        RestaurantTable table = new RestaurantTable();
        table.setFloorPlan(plan);
        table.setTableNumber("P-" + suffix.substring(0, 5));
        table.setCapacity(4);
        tables.save(table);
        tableId = table.getTableId();
    }

    @Test
    void callbackRejectsWrongAndMissingTokensBeforeParsingTheBody() throws Exception {
        UUID reservationId = bookWithCheckout();
        Payment payment = paymentFor(reservationId);
        String malformedBody = "not-json";

        mvc.perform(post("/api/payments/webhook").header("x-callback-token", "wrong")
                        .contentType(MediaType.APPLICATION_JSON).content(malformedBody))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/payments/webhook")
                        .contentType(MediaType.APPLICATION_JSON).content(malformedBody))
                .andExpect(status().isUnauthorized());

        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void paymentRetryEndpointStillRequiresJwt() throws Exception {
        UUID reservationId = bookWithCheckout();

        mvc.perform(post("/api/reservations/" + reservationId + "/payment/retry"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void staffCannotAcceptOrDeclineReservationsAwaitingPayment() throws Exception {
        UUID reservationId = bookWithCheckout();
        var staff = users.createWithRole("Payment Staff", "payment-staff-" + UUID.randomUUID() + "@example.com",
                "password123", Role.STAFF);
        String staffToken = tokens.createToken(staff);

        mvc.perform(patch("/api/reservations/" + reservationId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BOOKED\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/reservations/" + reservationId + "/status")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isConflict());
        assertEquals(ReservationStatus.PENDING_PAYMENT, reservations.findById(reservationId).orElseThrow().getStatus());
    }

    @Test
    void completedSessionWebhookPaysAndDoesNotRequireJwt() throws Exception {
        UUID reservationId = bookWithCheckout();
        Payment payment = paymentFor(reservationId);
        assertEquals(SESSION_ID, payment.getGatewayReference());

        mvc.perform(post("/api/payments/webhook")
                        .header("x-callback-token", CALLBACK_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionWebhook("payment_session.completed", "COMPLETED", payment, "500.00")))
                .andExpect(status().isOk());

        Payment paid = payments.findById(payment.getPaymentId()).orElseThrow();
        assertEquals(PaymentStatus.PAID, paid.getStatus());
        assertNotNull(paid.getPaidAt());
        assertEquals(ReservationStatus.BOOKED, reservations.findById(reservationId).orElseThrow().getStatus());
        postWebhook("{\"event\":\"unknown.event\",\"data\":{}}");
        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void expiredSessionWebhookMarksPaymentFailed() throws Exception {
        UUID reservationId = bookWithCheckout();
        Payment payment = paymentFor(reservationId);

        mvc.perform(post("/api/payments/webhook")
                        .header("x-callback-token", CALLBACK_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionWebhook("payment_session.expired", "EXPIRED", payment, "500.00")))
                .andExpect(status().isOk());

        assertEquals(PaymentStatus.FAILED, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void duplicateAndOutOfOrderCallbacksCannotRegressPaidStatus() throws Exception {
        UUID reservationId = bookWithCheckout();
        Payment payment = paymentFor(reservationId);
        String paid = sessionWebhook("payment_session.completed", "COMPLETED", payment, "500.00");
        String expired = sessionWebhook("payment_session.expired", "EXPIRED", payment, "500.00");

        postWebhook(paid);
        postWebhook(expired);
        postWebhook(paid);

        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
        assertEquals(1, payments.findByReservationReservationIdOrderByPaymentIdDesc(reservationId).size());
    }

    @Test
    void wrongPaidAmountLeavesPaymentPending() throws Exception {
        UUID reservationId = bookWithCheckout();
        Payment payment = paymentFor(reservationId);

        postWebhook(sessionWebhook("payment_session.completed", "COMPLETED", payment, "499.99"));

        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void paymentFailureWebhookMarksPaymentFailed() throws Exception {
        UUID reservationId = bookWithCheckout();
        Payment payment = paymentFor(reservationId);
        String payload = """
                {"event":"payment.failure","data":{"reference_id":"%s","status":"FAILED","currency":"PHP","request_amount":500.00}}
                """.formatted(payment.getPaymentId());

        postWebhook(payload);

        assertEquals(PaymentStatus.FAILED, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    @Test
    void xenditServerErrorKeepsReservationAndPaymentPending() throws Exception {
        expectCheckoutError(HttpStatus.INTERNAL_SERVER_ERROR);

        assertCheckoutFailureLeavesReservationPending();
    }

    @Test
    void xenditClientErrorKeepsReservationAndPaymentPending() throws Exception {
        expectCheckoutError(HttpStatus.UNAUTHORIZED);

        assertCheckoutFailureLeavesReservationPending();
    }

    private void assertCheckoutFailureLeavesReservationPending() throws Exception {
        var result = mvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.paymentUrl").doesNotExist())
                .andExpect(jsonPath("$.paymentMessage").value("Deposit checkout could not be created. Please retry payment."))
                .andReturn();

        UUID reservationId = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.reservationId"));
        assertTrue(reservations.existsById(reservationId));
        assertEquals(PaymentStatus.PENDING, paymentFor(reservationId).getStatus());
    }

    @Test
    void xenditNetworkErrorKeepsReservationAndPaymentPending() throws Exception {
        mockServer.expect(requestTo("https://api.xendit.co/sessions"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(request -> {
                    throw new IOException("simulated connection failure");
                });

        var result = mvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.paymentMessage").value("Deposit checkout could not be created. Please retry payment."))
                .andReturn();

        UUID reservationId = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.reservationId"));
        assertTrue(reservations.existsById(reservationId));
        assertEquals(PaymentStatus.PENDING, paymentFor(reservationId).getStatus());
    }

    @Test
    void reservationCancellationDoesNotChangePaymentBeforeWebhook() throws Exception {
        UUID reservationId = bookWithCheckout();
        Payment payment = paymentFor(reservationId);

        reservationService.cancel(dinerId, reservationId);

        assertEquals(PaymentStatus.PENDING, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
    }

    private UUID bookWithCheckout() throws Exception {
        expectCheckoutSuccess();
        var result = mvc.perform(post("/api/reservations")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.paymentUrl").value(PAYMENT_URL))
                .andReturn();
        return UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.reservationId"));
    }

    private String reservationRequest() {
        return "{\"date\":\"" + LocalDate.now().plusDays(5)
                + "\",\"time\":\"18:00\",\"partySize\":2,\"tableId\":\"" + tableId + "\"}";
    }

    private Payment paymentFor(UUID reservationId) {
        return payments.findByReservationReservationIdOrderByPaymentIdDesc(reservationId).stream()
                .findFirst().orElseThrow();
    }

    private String sessionWebhook(String event, String status, Payment payment, String amount) {
        return """
                {"event":"%s","data":{"payment_session_id":"%s","reference_id":"%s","status":"%s","amount":%s,"currency":"PHP"}}
                """.formatted(event, payment.getGatewayReference(), payment.getPaymentId(), status, amount);
    }

    private void postWebhook(String payload) throws Exception {
        mvc.perform(post("/api/payments/webhook")
                        .header("x-callback-token", CALLBACK_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());
    }

    private void expectCheckoutSuccess() {
        mockServer.expect(requestTo("https://api.xendit.co/sessions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", basicAuth("test-xendit-key")))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content()
                        .json("""
                                {
                                  "session_type": "PAY",
                                  "mode": "PAYMENT_LINK",
                                  "amount": 500.00,
                                  "currency": "PHP",
                                  "country": "PH",
                                  "capture_method": "AUTOMATIC",
                                  "cancel_return_url": "https://tabletap.example/failure"
                                }
                                """, false))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers.content()
                        .string(org.hamcrest.Matchers.containsString("\"reference_id\":\"")))
                .andExpect(request -> {
                    if (!(request instanceof MockClientHttpRequest mockRequest)) {
                        throw new AssertionError("Expected a mock HTTP request");
                    }
                    UUID referenceId = UUID.fromString(JsonPath.read(mockRequest.getBodyAsString(), "$.reference_id"));
                    Payment payment = payments.findById(referenceId).orElseThrow();
                    assertEquals(referenceId, payment.getPaymentId());
                    String successReturnUrl = JsonPath.read(mockRequest.getBodyAsString(), "$.success_return_url");
                    assertTrue(successReturnUrl.startsWith("https://tabletap.example/success?reservationId="));
                    assertTrue(successReturnUrl.contains(payment.getReservation().getReservationId().toString()));
                })
                .andRespond(withSuccess("""
                        {"payment_session_id":"%s","payment_link_url":"%s"}
                        """.formatted(SESSION_ID, PAYMENT_URL), MediaType.APPLICATION_JSON));
    }

    private void expectCheckoutError(HttpStatus status) {
        mockServer.expect(requestTo("https://api.xendit.co/sessions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", basicAuth("test-xendit-key")))
                .andRespond(status == HttpStatus.INTERNAL_SERVER_ERROR
                        ? withServerError()
                        : withStatus(status));
    }

    private String basicAuth(String key) {
        return "Basic " + Base64.getEncoder().encodeToString((key + ":").getBytes(StandardCharsets.UTF_8));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class MockHttpConfiguration {
        @Bean
        TestHttp testHttp() {
            RestClient.Builder builder = RestClient.builder();
            return new TestHttp(builder, MockRestServiceServer.bindTo(builder).build());
        }

        @Bean
        @Primary
        RestClient.Builder xenditTestRestClientBuilder(TestHttp testHttp) {
            return testHttp.builder;
        }

        @Bean
        MockRestServiceServer xenditMockRestServiceServer(TestHttp testHttp) {
            return testHttp.server;
        }
    }

    static class TestHttp {
        final RestClient.Builder builder;
        final MockRestServiceServer server;

        TestHttp(RestClient.Builder builder, MockRestServiceServer server) {
            this.builder = builder;
            this.server = server;
        }
    }
}
