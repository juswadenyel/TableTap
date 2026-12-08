package edu.cit.dingding.tabletap.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class RestXenditPaymentGateway implements XenditPaymentGateway {
    private final RestClient client;
    private final ObjectMapper mapper;
    private final String secretKey;
    private final String successUrl;
    private final String failureUrl;

    public RestXenditPaymentGateway(RestClient.Builder builder, ObjectMapper mapper,
            @Value("${xendit.secret-key:}") String secretKey,
            @Value("${app.payment.success-url:http://localhost:5173/reservations?payment=success}") String successUrl,
            @Value("${app.payment.failure-url:http://localhost:5173/reservations?payment=failed}") String failureUrl) {
        this.client = builder.baseUrl("https://api.xendit.co").build();
        this.mapper = mapper;
        this.secretKey = secretKey;
        this.successUrl = successUrl;
        this.failureUrl = failureUrl;
    }

    @Override
    public CheckoutSession createCheckout(BigDecimal amount, UUID reference) {
        if (secretKey.isBlank()) throw new IllegalStateException("Xendit secret key is not configured");

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("reference_id", reference.toString());
        request.put("session_type", "PAY");
        request.put("mode", "PAYMENT_LINK");
        request.put("amount", amount);
        request.put("currency", "PHP");
        request.put("country", "PH");
        request.put("capture_method", "AUTOMATIC");
        request.put("description", "TableTap reservation deposit");
        request.put("success_return_url", successUrl);
        request.put("cancel_return_url", failureUrl);

        String response = client.post()
                .uri("/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> headers.setBasicAuth(secretKey, ""))
                .body(request)
                .retrieve()
                .body(String.class);
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("Xendit returned an empty checkout response");
        }
        JsonNode root;
        try {
            root = mapper.readTree(response);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not parse Xendit checkout response", exception);
        }
        String sessionId = root.path("payment_session_id").asText();
        String checkoutUrl = root.path("payment_link_url").asText();
        if (sessionId.isBlank() || checkoutUrl.isBlank()) {
            throw new IllegalStateException("Xendit response omitted the session ID or payment link");
        }
        return new CheckoutSession(sessionId, checkoutUrl);
    }
}
