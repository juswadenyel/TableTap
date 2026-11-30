package edu.cit.dingding.tabletap.payment.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private final PaymentRepository payments;
    private final PayMongoGateway gateway;
    private final PayMongoSignatureVerifier verifier;
    private final ObjectMapper mapper;
    private final BigDecimal depositAmount;
    private final String webhookSecret;
    public PaymentService(PaymentRepository payments, PayMongoGateway gateway, PayMongoSignatureVerifier verifier,
            ObjectMapper mapper, @Value("${app.payment.deposit-amount:500.00}") BigDecimal depositAmount,
            @Value("${app.paymongo.webhook-secret:}") String webhookSecret) {
        this.payments = payments; this.gateway = gateway; this.verifier = verifier; this.mapper = mapper; this.depositAmount = depositAmount; this.webhookSecret = webhookSecret;
    }

    @Transactional
    public Payment createDeposit(Reservation reservation) {
        Payment payment = new Payment(); payment.setReservation(reservation); payment.setAmount(depositAmount);
        payment = payments.save(payment); payment.setPaymongoReference(payment.getPaymentId().toString());
        try {
            CheckoutSession checkout = gateway.createCheckout(depositAmount, payment.getPaymentId());
            payment.setCheckoutSessionId(checkout.id()); payment.setCheckoutUrl(checkout.url());
        } catch (Exception exception) {
            payment.setStatus(PaymentStatus.FAILED);
            log.warn("PayMongo checkout creation failed for payment {}: {}", payment.getPaymentId(), exception.getMessage());
        }
        return payments.save(payment);
    }

    @Transactional
    public void cancelPending(UUID reservationId) {
        payments.findByReservationReservationIdOrderByPaymentIdDesc(reservationId).stream()
                .filter(payment -> payment.getStatus() == PaymentStatus.PENDING)
                .forEach(payment -> { payment.setStatus(PaymentStatus.FAILED); payments.save(payment); });
    }

    @Transactional
    public void handleWebhook(String rawBody, String signature) {
        if (!verifier.verify(rawBody, signature, webhookSecret)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid PayMongo webhook signature");
        try {
            JsonNode root = mapper.readTree(rawBody);
            // Current PayMongo v2 shape: data.type + data.data.attributes. Keep the older shape
            // accepted as well so already-configured webhook endpoints continue to work.
            JsonNode event = root.path("data");
            JsonNode legacyAttributes = event.path("attributes");
            String eventType = event.path("type").asText(legacyAttributes.path("type").asText(""));
            JsonNode session = event.path("data");
            if (session.isMissingNode() || session.isNull()) session = legacyAttributes.path("data");
            String reference = session.path("attributes").path("reference_number").asText("");
            if (reference.isBlank()) reference = legacyAttributes.path("reference_number").asText("");
            if (reference.isBlank()) return;
            Payment payment = payments.findByPaymongoReference(reference).orElse(null); if (payment == null) return;
            PaymentStatus target = eventType.endsWith(".paid") ? PaymentStatus.PAID : eventType.endsWith(".failed") ? PaymentStatus.FAILED : null;
            if (target == null || payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == target) return;
            if (payment.getReservation().getStatus() == edu.cit.dingding.tabletap.reservation.model.ReservationStatus.CANCELLED) return;
            payment.setStatus(target); if (target == PaymentStatus.PAID) {
                payment.setPaidAt(LocalDateTime.now());
                JsonNode attempts = session.path("attributes").path("payments");
                if (attempts.isArray() && !attempts.isEmpty()) payment.setMethod(attempts.get(0).path("attributes").path("source").path("type").asText("HOSTED_CHECKOUT"));
            }
            payments.save(payment);
        } catch (ResponseStatusException exception) { throw exception; }
        catch (Exception exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed PayMongo webhook payload"); }
    }
}
