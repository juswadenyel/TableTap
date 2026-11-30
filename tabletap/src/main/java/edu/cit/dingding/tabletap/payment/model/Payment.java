package edu.cit.dingding.tabletap.payment.model;

import edu.cit.dingding.tabletap.reservation.model.Reservation;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity @Table(name = "payments")
@Getter @Setter @NoArgsConstructor
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID paymentId;
    @ManyToOne(optional = false) @JoinColumn(name = "reservation_id", nullable = false) private Reservation reservation;
    @Column(nullable = false, precision = 10, scale = 2) private BigDecimal amount;
    @Column(nullable = false) private String method = "HOSTED_CHECKOUT";
    @Enumerated(EnumType.STRING) @Column(nullable = false) private PaymentStatus status = PaymentStatus.PENDING;
    @Column(name = "paymongo_reference") private String paymongoReference;
    @Column(name = "checkout_session_id") private String checkoutSessionId;
    @Column(name = "checkout_url", length = 1000) private String checkoutUrl;
    private LocalDateTime paidAt;
}
