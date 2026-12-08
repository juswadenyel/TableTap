package edu.cit.dingding.tabletap.payment.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;
import edu.cit.dingding.tabletap.notification.model.NotificationType;
import edu.cit.dingding.tabletap.notification.service.ReservationEvent;
import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientResponseException;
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
    private final PaymentRepository payments;
    private final XenditPaymentGateway gateway;
    private final ObjectMapper mapper;
    private final ApplicationEventPublisher events;
    private final BigDecimal depositAmount;
    private final String callbackToken;

    public PaymentService(PaymentRepository payments, XenditPaymentGateway gateway, ObjectMapper mapper,
            ApplicationEventPublisher events,
            @Value("${app.payment.deposit-amount:500.00}") BigDecimal depositAmount,
            @Value("${xendit.callback-token:}") String callbackToken) {
        this.payments = payments;
        this.gateway = gateway;
        this.mapper = mapper;
        this.events = events;
        this.depositAmount = depositAmount;
        this.callbackToken = callbackToken;
    }

    @Transactional
    public Payment createDeposit(Reservation reservation) {
        Payment payment = new Payment();
        payment.setReservation(reservation);
        payment.setAmount(depositAmount);
        payment = payments.save(payment);
        payment.setGatewayReference(payment.getPaymentId().toString());
        try {
            CheckoutSession checkout = gateway.createCheckout(depositAmount, payment.getPaymentId(),
                    reservation.getReservationId());
            payment.setGatewayReference(checkout.id());
            payment.setCheckoutSessionId(checkout.id());
            payment.setCheckoutUrl(checkout.url());
        } catch (RestClientResponseException exception) {
            log.warn("Xendit checkout creation failed for payment {} with HTTP status {}. The reservation remains pending and can be retried.",
                    payment.getPaymentId(), exception.getStatusCode().value());
        } catch (ResourceAccessException exception) {
            log.warn("Xendit checkout creation failed for payment {} because the gateway could not be reached. The reservation remains pending and can be retried.",
                    payment.getPaymentId());
        }
        return payments.save(payment);
    }

    @Transactional
    public void handleWebhook(String rawBody, String receivedToken) {
        if (!isValidCallbackToken(receivedToken)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Xendit callback token");
        }

        try {
            JsonNode root = mapper.readTree(rawBody);
            JsonNode data = root.path("data");
            String event = root.path("event").asText("");
            PaymentStatus target = targetStatus(event, data.path("status").asText(""));
            if (target == null) return;

            Payment payment = findPayment(data);
            if (payment == null) return;
            if (target == PaymentStatus.PAID && !hasExpectedAmount(event, data, payment)) {
                log.warn("Ignoring Xendit paid callback with an unexpected currency or amount for payment {}",
                        payment.getPaymentId());
                return;
            }
            if (target == PaymentStatus.FAILED && payment.getStatus() != PaymentStatus.PENDING) return;
            if (target == PaymentStatus.PAID && payment.getStatus() == PaymentStatus.PAID) return;

            payment.setStatus(target);
            if (target == PaymentStatus.PAID) {
                payment.setPaidAt(LocalDateTime.now());
                Reservation reservation = payment.getReservation();
                if (reservation.getStatus() == ReservationStatus.PENDING_PAYMENT) {
                    reservation.setStatus(ReservationStatus.BOOKED);
                    reservation.setUpdatedAt(LocalDateTime.now());
                    events.publishEvent(new ReservationEvent(reservation.getReservationId(), NotificationType.CONFIRMATION));
                }
            }
            payments.save(payment);
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Xendit webhook payload");
        }
    }

    private boolean isValidCallbackToken(String receivedToken) {
        if (callbackToken.isBlank() || receivedToken == null) return false;
        return MessageDigest.isEqual(callbackToken.getBytes(StandardCharsets.UTF_8),
                receivedToken.getBytes(StandardCharsets.UTF_8));
    }

    private PaymentStatus targetStatus(String event, String status) {
        if ("payment_session.completed".equals(event) && "COMPLETED".equals(status)) return PaymentStatus.PAID;
        if ("payment_session.expired".equals(event) && "EXPIRED".equals(status)) return PaymentStatus.FAILED;
        if ("payment.capture".equals(event) && "SUCCEEDED".equals(status)) return PaymentStatus.PAID;
        if ("payment.failure".equals(event) && "FAILED".equals(status)) return PaymentStatus.FAILED;
        return null;
    }

    private Payment findPayment(JsonNode data) {
        String externalId = data.path("reference_id").asText("");
        if (!externalId.isBlank()) {
            try {
                Payment byId = payments.findById(UUID.fromString(externalId)).orElse(null);
                if (byId != null) return byId;
            } catch (IllegalArgumentException ignored) {
                // A provider reference can be non-UUID; try the stored gateway reference below.
            }
            Payment byReference = payments.findByGatewayReference(externalId).orElse(null);
            if (byReference != null) return byReference;
        }

        String gatewayReference = data.path("payment_session_id").asText("");
        return gatewayReference.isBlank()
                ? null
                : payments.findByGatewayReference(gatewayReference).orElse(null);
    }

    private boolean hasExpectedAmount(String event, JsonNode data, Payment payment) {
        if (!"PHP".equals(data.path("currency").asText(""))) return false;
        BigDecimal receivedAmount;
        if ("payment.capture".equals(event)) {
            receivedAmount = capturedAmount(data);
        } else {
            receivedAmount = decimal(data.path("amount"));
            if (receivedAmount == null) receivedAmount = decimal(data.path("request_amount"));
        }
        return receivedAmount != null && receivedAmount.compareTo(payment.getAmount()) == 0;
    }

    private BigDecimal capturedAmount(JsonNode data) {
        JsonNode captures = data.path("captures");
        if (!captures.isArray() || captures.isEmpty()) return decimal(data.path("request_amount"));

        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode capture : captures) {
            BigDecimal amount = decimal(capture.path("capture_amount"));
            if (amount == null) return null;
            total = total.add(amount);
        }
        return total;
    }

    private BigDecimal decimal(JsonNode value) {
        if (value.isMissingNode() || value.isNull()) return null;
        try {
            return new BigDecimal(value.asText());
        } catch (NumberFormatException exception) {
            return null;
        }
    }
}
