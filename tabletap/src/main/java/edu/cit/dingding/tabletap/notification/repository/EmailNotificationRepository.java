package edu.cit.dingding.tabletap.notification.repository;

import edu.cit.dingding.tabletap.notification.model.EmailNotification;
import edu.cit.dingding.tabletap.notification.model.NotificationType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
import java.util.List;

public interface EmailNotificationRepository extends JpaRepository<EmailNotification, UUID> {
    boolean existsByReservationReservationIdAndType(UUID reservationId, NotificationType type);
    List<EmailNotification> findByReservationReservationId(UUID reservationId);
}
