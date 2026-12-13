package edu.cit.dingding.tabletap.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.notification.service.DepositReceivedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String CURRENCY = "PHP";
    private static final Set<String> PAID_STATUSES = Set.of("PAID", "COMPLETED", "SUCCEEDED", "SETTLED");
    private static final Set<String> FAILED_STATUSES = Set.of("FAILED", "EXPIRED");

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
            log.info("Xendit webhook callback token invalid");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Xendit callback token");
        }
        log.info("Xendit webhook callback token valid");

        if (rawBody == null || rawBody.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Xendit webhook payload");
        }
        JsonNode root;
        try {
            root = mapper.readTree(rawBody);
        } catch (JacksonException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed Xendit webhook payload");
        }

        String event = root.path("event").asText("");
        log.info("Xendit webhook received event={}", event);
        JsonNode data = root.path("data");
        Payment payment = findPayment(data);
        if (payment == null) {
            log.info("Xendit webhook event={} did not match a stored payment", event);
            return;
        }

        PaymentStatus target = targetStatus(event, data.path("status").asText());
        if (target == null || !matchesExpectedAmount(data)) {
            log.info("Xendit webhook event={} ignored due to unsupported status or amount", event);
            return;
        }
        updatePaymentStatus(payment, target, "webhook");
    }

    @Transactional
    public PaymentStatus checkPaymentStatusOnReturn(String requestedStatus, String referenceId, String sessionId) {
        log.info("Xendit return fallback check status={} referenceIdPresent={} sessionIdPresent={}",
                requestedStatus, referenceId != null && !referenceId.isBlank(),
                sessionId != null && !sessionId.isBlank());

        Payment payment = findPaymentForReturn(referenceId, sessionId);
        if (payment == null) {
            log.info("Xendit return fallback could not find a stored payment");
            return null;
        }

        String storedSessionId = payment.getCheckoutSessionId();
        if (storedSessionId == null || storedSessionId.isBlank()) {
            storedSessionId = payment.getGatewayReference();
        }
        if (storedSessionId == null || storedSessionId.isBlank()) {
            log.info("Xendit return fallback has no stored session ID for paymentId={}", payment.getPaymentId());
            return null;
        }

        XenditPaymentSession session;
        try {
            session = gateway.fetchPaymentSession(storedSessionId);
        } catch (RestClientException | IllegalStateException exception) {
            log.error("Xendit return fallback status check failed for paymentId={}",
                    payment.getPaymentId(), exception);
            return null;
        }

        if (session.referenceId() != null && !session.referenceId().isBlank()
                && !payment.getPaymentId().toString().equals(session.referenceId())) {
            log.warn("Xendit return fallback reference mismatch for paymentId={}", payment.getPaymentId());
            return null;
        }

        PaymentStatus target = targetStatus(session.status());
        if (target == null || !matchesExpectedAmount(session.currency(), session.amount())) {
            log.info("Xendit return fallback found unverified session status={} for paymentId={}",
                    session.status(), payment.getPaymentId());
            return null;
        }

        updatePaymentStatus(payment, target, "return");
        return target;
    }

    private Payment findPayment(JsonNode data) {
        String referenceId = data.path("reference_id").asText("");
        if (!referenceId.isBlank()) {
            try {
                Payment byId = payments.findByPaymentIdForUpdate(UUID.fromString(referenceId)).orElse(null);
                if (byId != null) return byId;
            } catch (IllegalArgumentException ignored) {
                // Xendit references can also be arbitrary strings; try the stored gateway reference.
            }
            Payment byReference = payments.findByGatewayReferenceForUpdate(referenceId).orElse(null);
            if (byReference != null) return byReference;
        }

        String sessionId = data.path("payment_session_id").asText("");
        if (sessionId.isBlank()) return null;
        return payments.findByCheckoutSessionIdForUpdate(sessionId)
                .or(() -> payments.findByGatewayReferenceForUpdate(sessionId))
                .orElse(null);
    }

    private PaymentStatus targetStatus(String event, String status) {
        String normalizedEvent = event.toLowerCase(Locale.ROOT);
        String normalizedStatus = status.toUpperCase(Locale.ROOT);
        if (normalizedEvent.equals("payment_session.expired")
                || normalizedEvent.equals("payment_session.failed")
                || normalizedEvent.equals("payment.failure")
                || normalizedEvent.equals("payment.failed")) {
            return FAILED_STATUSES.contains(normalizedStatus) ? PaymentStatus.FAILED : null;
        }
        if ((normalizedEvent.startsWith("payment_session.") || normalizedEvent.startsWith("payment."))
                && (PAID_STATUSES.contains(normalizedStatus) || normalizedStatus.isBlank())
                && (normalizedEvent.endsWith(".completed") || normalizedEvent.endsWith(".succeeded")
                || normalizedEvent.endsWith(".paid") || normalizedEvent.endsWith(".settled")
                || normalizedEvent.equals("payment.capture"))) {
            return PaymentStatus.PAID;
        }
        return null;
    }

    private PaymentStatus targetStatus(String status) {
        String normalizedStatus = status.toUpperCase(Locale.ROOT);
        if (PAID_STATUSES.contains(normalizedStatus)) return PaymentStatus.PAID;
        if (FAILED_STATUSES.contains(normalizedStatus)) return PaymentStatus.FAILED;
        return null;
    }

    private Payment findPaymentForReturn(String referenceId, String sessionId) {
        if (referenceId != null && !referenceId.isBlank()) {
            try {
                Payment byId = payments.findByPaymentIdForUpdate(UUID.fromString(referenceId)).orElse(null);
                if (byId != null) return byId;
            } catch (IllegalArgumentException ignored) {
                // A non-UUID reference can still match a stored gateway reference.
            }
            Payment byReference = payments.findByGatewayReferenceForUpdate(referenceId).orElse(null);
            if (byReference != null) return byReference;
        }
        if (sessionId == null || sessionId.isBlank()) return null;
        return payments.findByCheckoutSessionIdForUpdate(sessionId)
                .or(() -> payments.findByGatewayReferenceForUpdate(sessionId))
                .orElse(null);
    }

    private void updatePaymentStatus(Payment payment, PaymentStatus target, String source) {
        PaymentStatus previousStatus = payment.getStatus();
        if (previousStatus == PaymentStatus.PAID && target == PaymentStatus.FAILED) {
            log.info("Xendit payment status downgrade ignored paymentId={} source={}",
                    payment.getPaymentId(), source);
            return;
        }

        boolean statusChanged = previousStatus != target;
        boolean paymentChanged = statusChanged;
        if (statusChanged) payment.setStatus(target);
        if (target == PaymentStatus.PAID) {
            if (payment.getPaidAt() == null) {
                payment.setPaidAt(LocalDateTime.now());
                paymentChanged = true;
            }
            if (!"XENDIT_PAYMENT_SESSION".equals(payment.getMethod())) {
                payment.setMethod("XENDIT_PAYMENT_SESSION");
                paymentChanged = true;
            }
        }
        if (paymentChanged) {
            payments.save(payment);
            log.info("Xendit payment status updated paymentId={} from={} to={} source={}",
                    payment.getPaymentId(), previousStatus, target, source);
        }

        if (target == PaymentStatus.PAID) {
            Reservation reservation = payment.getReservation();
            if (reservation.getStatus() == ReservationStatus.BOOKED
                    && Boolean.FALSE.equals(reservation.getOwnerAccepted())) {
                reservation.setOwnerAccepted(true);
                reservation.setUpdatedAt(LocalDateTime.now());
                log.info("Xendit reservation status updated reservationId={} ownerAccepted=false->true source={}",
                        reservation.getReservationId(), source);
            }
            if (statusChanged && reservation.getStatus() == ReservationStatus.BOOKED) {
                events.publishEvent(new DepositReceivedEvent(reservation.getReservationId()));
            }
        }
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
                    && matchesExpectedAmount(currency, new BigDecimal(amountNode.asText()));
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private boolean matchesExpectedAmount(String currency, BigDecimal amount) {
        return CURRENCY.equals(currency) && amount != null && amount.compareTo(depositAmount) == 0;
    }
}
