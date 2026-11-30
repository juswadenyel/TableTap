package edu.cit.dingding.tabletap;

import com.jayway.jsonpath.JsonPath;
import edu.cit.dingding.tabletap.auth.service.TokenService;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.payment.service.CheckoutSession;
import edu.cit.dingding.tabletap.payment.service.PayMongoGateway;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Base64;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"app.payment.enabled=true", "app.paymongo.secret-key=test-paymongo-key", "app.paymongo.webhook-secret=test-webhook-secret", "app.resend.api-key="})
@AutoConfigureMockMvc
class PaymentIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private TokenService tokens;
    @Autowired private FloorPlanRepository plans;
    @Autowired private RestaurantTableRepository tables;
    @Autowired private PaymentRepository payments;
    @MockitoBean private PayMongoGateway gateway;
    private String token;
    private UUID tableId;

    @BeforeEach void setup() {
        String suffix = UUID.randomUUID().toString();
        var diner = users.registerDiner("Payment Test", "payment-" + suffix + "@example.com", "1234567", "password123"); token = tokens.createToken(diner);
        FloorPlan plan = new FloorPlan(); plan.setName("Payment floor " + suffix); plans.save(plan);
        RestaurantTable table = new RestaurantTable(); table.setFloorPlan(plan); table.setTableNumber("P-" + suffix.substring(0, 5)); table.setCapacity(4); tables.save(table); tableId = table.getTableId();
        when(gateway.createCheckout(any(), any())).thenAnswer(call -> new CheckoutSession("cs_test", "https://checkout.example/test"));
    }

    private String book() throws Exception {
        String body = "{\"date\":\"" + LocalDate.now().plusDays(5) + "\",\"time\":\"18:00\",\"partySize\":2,\"tableId\":\"" + tableId + "\"}";
        var result = mvc.perform(post("/api/reservations").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.paymentStatus").value("PENDING")).andExpect(jsonPath("$.paymentUrl").value("https://checkout.example/test")).andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.paymentStatus");
    }

    @Test void webhookRequiresValidSignatureAndIsIdempotent() throws Exception {
        book(); var payment = payments.findAll().stream().filter(p -> p.getCheckoutSessionId().equals("cs_test")).findFirst().orElseThrow();
        long timestamp = System.currentTimeMillis() / 1000;
        String payload = "{\"data\":{\"attributes\":{\"type\":\"checkout_session.payment.paid\",\"livemode\":false,\"data\":{\"id\":\"cs_test\",\"attributes\":{\"reference_number\":\"" + payment.getPaymongoReference() + "\",\"payments\":[{\"attributes\":{\"source\":{\"type\":\"gcash\"}}}]}}}}}";
        String signature = signature(timestamp, payload);
        mvc.perform(post("/api/payments/webhook").header("Paymongo-Signature", "t=" + timestamp + ",te=bad,li=").contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/payments/webhook").header("Paymongo-Signature", "t=" + timestamp + ",te=" + signature + ",li=").contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isNoContent());
        assertEquals(PaymentStatus.PAID, payments.findById(payment.getPaymentId()).orElseThrow().getStatus());
        mvc.perform(post("/api/payments/webhook").header("Paymongo-Signature", "t=" + timestamp + ",te=" + signature + ",li=").contentType(MediaType.APPLICATION_JSON).content(payload)).andExpect(status().isNoContent());
        assertEquals(1, payments.findByReservationReservationIdOrderByPaymentIdDesc(payment.getReservation().getReservationId()).size());
    }

    private String signature(long timestamp, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec("test-webhook-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return java.util.HexFormat.of().formatHex(mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8)));
    }
}
