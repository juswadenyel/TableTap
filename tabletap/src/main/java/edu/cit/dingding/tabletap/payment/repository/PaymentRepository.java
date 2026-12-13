package edu.cit.dingding.tabletap.payment.repository;

import edu.cit.dingding.tabletap.payment.model.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findByReservationReservationIdOrderByPaymentIdDesc(UUID reservationId);
    Optional<Payment> findByGatewayReference(String reference);
    Optional<Payment> findByCheckoutSessionId(String sessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.paymentId = :paymentId")
    Optional<Payment> findByPaymentIdForUpdate(@Param("paymentId") UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.gatewayReference = :reference")
    Optional<Payment> findByGatewayReferenceForUpdate(@Param("reference") String reference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.checkoutSessionId = :sessionId")
    Optional<Payment> findByCheckoutSessionIdForUpdate(@Param("sessionId") String sessionId);
}
