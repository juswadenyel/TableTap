package edu.cit.dingding.tabletap.payment.service;

import tools.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Component
public class XenditPaymentGateway {
    private final RestClient client;
    private final String secretKey;
    private final String successUrl;
    private final String failureUrl;

    public XenditPaymentGateway(RestClient.Builder clientBuilder,
            @Value("${xendit.secret-key:}") String secretKey,
            @Value("${app.payment.success-url:}") String successUrl,
            @Value("${app.payment.failure-url:}") String failureUrl) {
        this.client = clientBuilder.baseUrl("https://api.xendit.co").build();
        this.secretKey = secretKey;
        this.successUrl = successUrl;
        this.failureUrl = failureUrl;
    }

    public CheckoutSession createCheckout(BigDecimal amount, UUID paymentId, UUID reservationId) {
        if (secretKey.isBlank()) throw new IllegalStateException("Xendit secret key is not configured");

        Map<String, Object> request = Map.ofEntries(
                Map.entry("reference_id", paymentId.toString()),
                Map.entry("session_type", "PAY"),
                Map.entry("mode", "PAYMENT_LINK"),
                Map.entry("amount", amount),
                Map.entry("currency", "PHP"),
                Map.entry("country", "PH"),
                Map.entry("capture_method", "AUTOMATIC"),
                Map.entry("allow_save_payment_method", "DISABLED"),
                Map.entry("locale", "en"),
                Map.entry("description", "TableTap reservation deposit"),
                Map.entry("success_return_url", UriComponentsBuilder.fromUriString(successUrl)
                        .queryParam("reservationId", reservationId).build().toUriString()),
                Map.entry("cancel_return_url", failureUrl));

        JsonNode response = client.post().uri("/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> headers.setBasicAuth(secretKey, ""))
                .body(request)
                .retrieve()
                .body(JsonNode.class);
        if (response == null) throw new IllegalStateException("Xendit returned an empty checkout response");

        String sessionId = response.path("payment_session_id").asText("");
        String paymentUrl = response.path("payment_link_url").asText("");
        if (sessionId.isBlank() || paymentUrl.isBlank()) {
            throw new IllegalStateException("Xendit checkout response is missing its session ID or payment URL");
        }
        return new CheckoutSession(sessionId, paymentUrl);
    }
}
