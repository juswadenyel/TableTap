package edu.cit.dingding.tabletap.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.List;
import java.util.Map;

@Component
public class RestResendClient implements ResendClient {
    private final RestClient client;
    private final String apiKey, from;
    public RestResendClient(@Value("${app.resend.api-key:}") String apiKey,
            @Value("${app.resend.from:TableTap <onboarding@resend.dev>}") String from) {
        this.client = RestClient.create("https://api.resend.com"); this.apiKey = apiKey; this.from = from;
    }
    @Override public void send(String to, String subject, String html) {
        client.post().uri("/emails").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + apiKey)
                .body(Map.of("from", from, "to", List.of(to), "subject", subject, "html", html))
                .retrieve().toBodilessEntity();
    }
}
