package edu.cit.dingding.tabletap;

import tools.jackson.databind.ObjectMapper;
import edu.cit.dingding.tabletap.payment.service.CheckoutSession;
import edu.cit.dingding.tabletap.payment.service.RestXenditPaymentGateway;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class RestXenditPaymentGatewayTests {
    @Test
    void createsHostedPhilippinesPaymentSessionUsingBasicAuth() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        UUID paymentId = UUID.randomUUID();
        String basicAuth = "Basic " + Base64.getEncoder()
                .encodeToString("test-secret:".getBytes(StandardCharsets.UTF_8));

        server.expect(requestTo("https://api.xendit.co/sessions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", basicAuth))
                .andExpect(content().json("""
                        {
                          "reference_id": "%s",
                          "session_type": "PAY",
                          "mode": "PAYMENT_LINK",
                          "amount": 500.00,
                          "currency": "PHP",
                          "country": "PH",
                          "capture_method": "AUTOMATIC",
                          "success_return_url": "https://tabletap.example/reservations?payment=success&reference_id=%s",
                          "cancel_return_url": "https://tabletap.example/reservations?payment=failed&reference_id=%s"
                        }
                        """.formatted(paymentId, paymentId, paymentId), false))
                .andRespond(withSuccess("""
                        {
                          "payment_session_id": "ps_test",
                          "payment_link_url": "https://checkout.xendit.co/test"
                        }
                        """, MediaType.APPLICATION_JSON));

        RestXenditPaymentGateway gateway = new RestXenditPaymentGateway(builder, new ObjectMapper(),
                "test-secret", "https://tabletap.example/reservations?payment=success",
                "https://tabletap.example/reservations?payment=failed");
        CheckoutSession checkout = gateway.createCheckout(new BigDecimal("500.00"), paymentId);

        assertEquals("ps_test", checkout.id());
        assertEquals("https://checkout.xendit.co/test", checkout.url());
        server.verify();
    }

    @Test
    void fetchesPaymentSessionStatusUsingStoredSessionIdAndBasicAuth() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String basicAuth = "Basic " + Base64.getEncoder()
                .encodeToString("test-secret:".getBytes(StandardCharsets.UTF_8));

        server.expect(requestTo("https://api.xendit.co/sessions/ps_test"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", basicAuth))
                .andRespond(withSuccess("""
                        {
                          "reference_id": "payment-reference",
                          "status": "COMPLETED",
                          "currency": "PHP",
                          "amount": 500.00
                        }
                        """, MediaType.APPLICATION_JSON));

        RestXenditPaymentGateway gateway = new RestXenditPaymentGateway(builder, new ObjectMapper(),
                "test-secret", "https://tabletap.example/return?status=success",
                "https://tabletap.example/return?status=failed");
        var session = gateway.fetchPaymentSession("ps_test");

        assertEquals("payment-reference", session.referenceId());
        assertEquals("COMPLETED", session.status());
        assertEquals("PHP", session.currency());
        assertEquals(0, new BigDecimal("500.00").compareTo(session.amount()));
        server.verify();
    }
}
