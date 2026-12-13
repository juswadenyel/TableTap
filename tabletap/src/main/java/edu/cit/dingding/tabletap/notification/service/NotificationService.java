package edu.cit.dingding.tabletap.notification.service;

import edu.cit.dingding.tabletap.notification.model.EmailNotification;
import edu.cit.dingding.tabletap.notification.model.NotificationStatus;
import edu.cit.dingding.tabletap.notification.model.NotificationType;
import edu.cit.dingding.tabletap.notification.repository.EmailNotificationRepository;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientResponseException;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final EmailNotificationRepository notifications;
    private final ReservationRepository reservations;
    private final ResendClient resend;
    private final Environment environment;
    private final String apiKey;
    private final ObjectProvider<NotificationService> self;
    public NotificationService(EmailNotificationRepository notifications, ReservationRepository reservations,
            ResendClient resend, Environment environment, @Value("${app.resend.api-key:}") String apiKey,
            ObjectProvider<NotificationService> self) {
        this.notifications = notifications; this.reservations = reservations; this.resend = resend; this.environment = environment; this.apiKey = apiKey; this.self = self;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterReservationCommit(ReservationEvent event) {
        try { self.getObject().send(event.reservationId(), event.type()); }
        catch (Exception exception) { log.error("Could not process reservation notification for {} ({})", event.reservationId(), event.type(), exception); }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void afterDepositReceived(DepositReceivedEvent event) {
        try { self.getObject().sendDepositReceived(event.reservationId()); }
        catch (Exception exception) {
            log.error("Deposit email failed status=unavailable body={}", exception.getMessage(), exception);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void sendDepositReceived(UUID reservationId) {
        Reservation reservation = reservations.findById(reservationId).orElse(null);
        if (reservation == null) {
            log.error("Deposit email failed status=not_found body=Reservation {} was not found", reservationId);
            return;
        }

        String recipient = reservation.getUser().getEmail();
        String restaurantName = reservation.getTable().getFloorPlan().getRestaurant() == null
                ? "Restaurant name unavailable"
                : escape(reservation.getTable().getFloorPlan().getRestaurant().getName());
        String subject = "Deposit received, your reservation is confirmed";
        String body = "<p>Hello " + escape(reservation.getUser().getFullName())
                + ",</p><p>Deposit received, your reservation is confirmed.</p>"
                + "<p>Restaurant: " + restaurantName
                + "<br>Date: " + reservation.getReservationDate()
                + "<br>Time: " + reservation.getStartTime()
                + "<br>Table: " + escape(reservation.getTable().getTableNumber())
                + "<br>Guests: " + reservation.getPartySize() + "</p>";

        log.info("Sending email to {}", recipient);
        try {
            if (apiKey.isBlank()) throw new IllegalStateException("Resend API key is not configured");
            resend.send(recipient, subject, body);
            log.info("Email sent");
        } catch (RestClientResponseException exception) {
            log.error("Email send failed status={} body={}",
                    exception.getStatusCode().value(), exception.getResponseBodyAsString());
        } catch (Exception exception) {
            log.error("Email send failed status=unavailable body={}", exception.getMessage());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void send(UUID reservationId, NotificationType type) {
        if (type == NotificationType.REMINDER && notifications.existsByReservationReservationIdAndType(reservationId, type)) return;
        Reservation reservation = reservations.findById(reservationId).orElse(null); if (reservation == null) return;
        EmailNotification record = new EmailNotification(); record.setReservation(reservation); record.setType(type);
        try {
            boolean pendingAcceptance = reservation.getStatus() == edu.cit.dingding.tabletap.reservation.model.ReservationStatus.BOOKED && Boolean.FALSE.equals(reservation.getOwnerAccepted());
            String subject = type == NotificationType.CONFIRMATION && pendingAcceptance ? "TableTap reservation request received" : switch (type) { case CONFIRMATION -> "TableTap reservation confirmation"; case CHANGE_NOTICE -> "Your TableTap reservation changed"; case REMINDER -> "Your TableTap reservation is coming up"; };
            String statusMessage = pendingAcceptance ? "is waiting for the restaurant to accept your request" : "is " + reservation.getStatus().name().toLowerCase().replace('_', ' ');
            String restaurantName = reservation.getTable().getFloorPlan().getRestaurant() == null
                    ? "Restaurant name unavailable"
                    : escape(reservation.getTable().getFloorPlan().getRestaurant().getName());
            String body = "<p>Hello " + escape(reservation.getUser().getFullName())
                    + ",</p><p>Your reservation at " + restaurantName + " for " + reservation.getPartySize()
                    + " guests on " + reservation.getReservationDate() + " at " + reservation.getStartTime()
                    + " at table " + escape(reservation.getTable().getTableNumber()) + " " + statusMessage + ".</p>";
            if (apiKey.isBlank()) {
                if (environment.acceptsProfiles(org.springframework.core.env.Profiles.of("dev"))) {
                    log.info("Development reservation email to {}: {} — {}", reservation.getUser().getEmail(), subject, body);
                    record.setStatus(NotificationStatus.LOGGED);
                } else {
                    throw new IllegalStateException("Resend API key is not configured");
                }
            } else {
                resend.send(reservation.getUser().getEmail(), subject, body); record.setStatus(NotificationStatus.SENT); record.setSentAt(LocalDateTime.now());
            }
        } catch (Exception exception) {
            record.setStatus(NotificationStatus.FAILED);
            log.warn("Reservation email delivery failed for reservation {} and type {}", reservationId, type);
        }
        notifications.save(record);
    }

    private String escape(String text) { return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;"); }
}
