package edu.cit.dingding.tabletap.reservation.model;

import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.user.model.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "reservations", indexes = @Index(name = "idx_reservation_slot", columnList = "reservation_date,table_id,status"))
@Getter @Setter @NoArgsConstructor
public class Reservation {
    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private UUID reservationId;
    @ManyToOne(optional = false) @JoinColumn(name = "user_id", nullable = false)
    private User user;
    @ManyToOne(optional = false) @JoinColumn(name = "table_id", nullable = false)
    private RestaurantTable table;
    @Column(nullable = false) private LocalDate reservationDate;
    @Column(nullable = false) private LocalTime startTime;
    @Column(nullable = false) private LocalTime endTime;
    @Column(nullable = false) private int partySize;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private ReservationStatus status = ReservationStatus.BOOKED;
    // Nullable for existing rows: null is treated as previously confirmed.
    @Column(name = "owner_accepted") private Boolean ownerAccepted = true;
    @Column(nullable = false) private LocalDateTime createdAt = LocalDateTime.now();
    @Column(nullable = false) private LocalDateTime updatedAt = LocalDateTime.now();
}
