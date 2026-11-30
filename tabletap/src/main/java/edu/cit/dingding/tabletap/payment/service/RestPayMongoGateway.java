package edu.cit.dingding.tabletap.payment.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class RestPayMongoGateway implements PayMongoGateway {
    private final RestClient client = RestClient.create("https://api.paymongo.com");
    private final ObjectMapper mapper;
    private final String secretKey, frontendUrl;
    public RestPayMongoGateway(ObjectMapper mapper, @Value("${app.paymongo.secret-key:}") String secretKey,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.mapper = mapper; this.secretKey = secretKey; this.frontendUrl = frontendUrl;
    }
    @Override public CheckoutSession createCheckout(BigDecimal amount, UUID reference) {
        if (secretKey.isBlank()) throw new IllegalStateException("PayMongo secret key is not configured");
        long cents = amount.movePointRight(2).longValueExact();
        Map<String,Object> item = Map.of("name", "TableTap reservation deposit", "amount", cents, "currency", "PHP", "quantity", 1);
        // GoTyme is available to diners through QR Ph; it is not a separate PayMongo method type.
        Map<String,Object> attributes = Map.of("line_items", List.of(item), "payment_method_types", List.of("card", "gcash", "qrph"),
                "success_url", frontendUrl + "/reservations?payment=success", "cancel_url", frontendUrl + "/reservations?payment=cancelled",
                "reference_number", reference.toString());
        Map<String,Object> body = Map.of("data", Map.of("attributes", attributes));
        String response = client.post().uri("/v2/checkout_sessions").contentType(MediaType.APPLICATION_JSON)
                .headers(h -> h.setBasicAuth(secretKey, "")).body(body).retrieve().body(String.class);
        try {
            JsonNode root = mapper.readTree(response); return new CheckoutSession(root.path("data").path("id").asText(), root.path("data").path("attributes").path("checkout_url").asText());
        } catch (Exception exception) { throw new IllegalStateException("Invalid PayMongo checkout response", exception); }
    }
}
