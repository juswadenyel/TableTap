package edu.cit.dingding.tabletap.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String CURRENCY = "PHP";

    private final PaymentRepository payments;
    private final XenditPaymentGateway gateway;
    private final ObjectMapper mapper;
    private final BigDecimal depositAmount;
    private final String callbackToken;

    public PaymentService(PaymentRepository payments, XenditPaymentGateway gateway, ObjectMapper mapper,
            @Value("${app.payment.deposit-amount:500.00}") BigDecimal depositAmount,
            @Value("${xendit.callback-token:}") String callbackToken) {
        this.payments = payments;
        this.gateway = gateway;
        this.mapper = mapper;
        this.depositAmount = depositAmount;
        this.callbackToken = callbackToken;
    }

    @Transactional
    public Payment createDeposit(Reservation reservation) {
        Payment payment = new Payment();
        payment.setReservation(reservation);
        payment.setAmount(depositAmount);
        payment = payments.save(payment);
        try {
            CheckoutSession checkout = gateway.createCheckout(depositAmount, payment.getPaymentId());
            payment.setGatewayReference(checkout.id());
            payment.setCheckoutSessionId(checkout.id());
            payment.setCheckoutUrl(checkout.url());
        } catch (ResourceAccessException | HttpServerErrorException exception) {
            log.warn("Xendit checkout creation failed for payment {} ({})",
                    payment.getPaymentId(), exception.getClass().getSimpleName());
        }
        return payments.save(payment);
    }

    @Transactional
    public void handleWebhook(String rawBody, String receivedToken) {
        byte[] expectedToken = (callbackToken == null ? "" : callbackToken).getBytes(StandardCharsets.UTF_8);
        byte[] suppliedToken = (receivedToken == null ? "" : receivedToken).getBytes(StandardCharsets.UTF_8);
        boolean tokenMatches = MessageDigest.isEqual(expectedToken, suppliedToken);
        if (callbackToken == null || callbackToken.isBlank() || !tokenMatches) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Xendit callback token");
        }

        if (rawBody == null || rawBody.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Xendit webhook payload");
        }
        JsonNode root;
        try {
            root = mapper.readTree(rawBody);
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Xendit webhook payload");
        }

        JsonNode data = root.path("data");
        Payment payment = findPayment(data);
        if (payment == null) return;

        PaymentStatus target = targetStatus(root.path("event").asText(), data.path("status").asText());
        if (target == null || !matchesExpectedAmount(data)) return;
        if (payment.getStatus() == PaymentStatus.PAID && target == PaymentStatus.FAILED) return;
        if (payment.getStatus() == target) return;

        payment.setStatus(target);
        if (target == PaymentStatus.PAID) {
            payment.setPaidAt(LocalDateTime.now());
            payment.setMethod("XENDIT_PAYMENT_SESSION");
        }
        payments.save(payment);
    }

    private Payment findPayment(JsonNode data) {
        String referenceId = data.path("reference_id").asText("");
        if (!referenceId.isBlank()) {
            try {
                Payment byId = payments.findById(UUID.fromString(referenceId)).orElse(null);
                if (byId != null) return byId;
            } catch (IllegalArgumentException ignored) {
                // Xendit references can also be arbitrary strings; try the stored gateway reference.
            }
            Payment byReference = payments.findByGatewayReference(referenceId).orElse(null);
            if (byReference != null) return byReference;
        }

        String sessionId = data.path("payment_session_id").asText("");
        return sessionId.isBlank() ? null : payments.findByGatewayReference(sessionId).orElse(null);
    }

    private PaymentStatus targetStatus(String event, String status) {
        if ("payment_session.completed".equals(event) && "COMPLETED".equals(status)) return PaymentStatus.PAID;
        if ("payment_session.expired".equals(event) && "EXPIRED".equals(status)) return PaymentStatus.FAILED;
        if ("payment.capture".equals(event) && "SUCCEEDED".equals(status)) return PaymentStatus.PAID;
        if ("payment.failure".equals(event) && "FAILED".equals(status)) return PaymentStatus.FAILED;
        return null;
    }

    private boolean matchesExpectedAmount(JsonNode data) {
        String currency = data.path("currency").asText("");
        if (!CURRENCY.equals(currency)) return false;
        try {
            JsonNode captures = data.path("captures");
            if (captures.isArray() && !captures.isEmpty()) {
                BigDecimal capturedAmount = BigDecimal.ZERO;
                for (JsonNode capture : captures) {
                    JsonNode captureAmount = capture.path("capture_amount");
                    if (captureAmount.isMissingNode() || captureAmount.isNull()) return false;
                    capturedAmount = capturedAmount.add(new BigDecimal(captureAmount.asText()));
                }
                return capturedAmount.compareTo(depositAmount) == 0;
            }

            JsonNode amountNode = data.hasNonNull("amount") ? data.path("amount") : data.path("request_amount");
            return !amountNode.isMissingNode() && !amountNode.isNull()
                    && new BigDecimal(amountNode.asText()).compareTo(depositAmount) == 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }
}
