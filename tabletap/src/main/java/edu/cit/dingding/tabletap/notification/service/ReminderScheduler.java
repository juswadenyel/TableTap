package edu.cit.dingding.tabletap.notification.service;

import edu.cit.dingding.tabletap.notification.model.NotificationType;
import edu.cit.dingding.tabletap.notification.repository.EmailNotificationRepository;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class ReminderScheduler {
    private final ReservationRepository reservations;
    private final EmailNotificationRepository notifications;
    private final NotificationService service;
    private final int leadMinutes;
    public ReminderScheduler(ReservationRepository reservations, EmailNotificationRepository notifications,
            NotificationService service, @Value("${app.reservation.reminder-lead-minutes:60}") int leadMinutes) {
        this.reservations = reservations; this.notifications = notifications; this.service = service; this.leadMinutes = leadMinutes;
    }
    @Scheduled(fixedDelayString = "${app.reservation.reminder-poll-ms:60000}")
    public void sendDue() {
        LocalDateTime now = LocalDateTime.now(), deadline = now.plusMinutes(leadMinutes);
        for (LocalDate date = now.toLocalDate(); !date.isAfter(deadline.toLocalDate()); date = date.plusDays(1)) {
            for (var reservation : reservations.findByReservationDateAndStatusIn(date, List.of(ReservationStatus.BOOKED, ReservationStatus.SEATED))) {
                LocalDateTime start = LocalDateTime.of(reservation.getReservationDate(), reservation.getStartTime());
                if (start.isAfter(now) && !start.isAfter(deadline) && !notifications.existsByReservationReservationIdAndType(reservation.getReservationId(), NotificationType.REMINDER)) {
                    service.send(reservation.getReservationId(), NotificationType.REMINDER);
                }
            }
        }
    }
}
