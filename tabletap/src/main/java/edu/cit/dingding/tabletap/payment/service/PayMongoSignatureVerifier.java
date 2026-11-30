package edu.cit.dingding.tabletap.payment.service;

import org.springframework.stereotype.Component;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Component
public class PayMongoSignatureVerifier {
    public boolean verify(String rawBody, String header, String secret) {
        if (secret == null || secret.isBlank() || rawBody == null || header == null) return false;
        try {
            Map<String,String> parts = new HashMap<>();
            for (String part : header.split(",")) { String[] pair = part.trim().split("=", 2); if (pair.length == 2) parts.put(pair[0], pair[1]); }
            String timestamp = parts.get("t"); if (timestamp == null) return false;
            long epoch = Long.parseLong(timestamp);
            if (Math.abs(Instant.now().getEpochSecond() - epoch) > 300) return false;
            Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = java.util.HexFormat.of().formatHex(mac.doFinal((timestamp + "." + rawBody).getBytes(StandardCharsets.UTF_8)));
            boolean live = java.util.regex.Pattern.compile("\\\"livemode\\\"\\s*:\\s*true").matcher(rawBody).find();
            String supplied = parts.get(live ? "li" : "te");
            return supplied != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), supplied.getBytes(StandardCharsets.US_ASCII));
        } catch (Exception exception) { return false; }
    }
}
