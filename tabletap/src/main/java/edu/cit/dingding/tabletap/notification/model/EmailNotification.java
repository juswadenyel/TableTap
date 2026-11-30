package edu.cit.dingding.tabletap.notification.model;

import edu.cit.dingding.tabletap.reservation.model.Reservation;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity @Table(name = "email_notifications")
@Getter @Setter @NoArgsConstructor
public class EmailNotification {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID notificationId;
    @ManyToOne(optional = false) @JoinColumn(name = "reservation_id", nullable = false) private Reservation reservation;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private NotificationType type;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private NotificationStatus status;
    private LocalDateTime sentAt;
}
