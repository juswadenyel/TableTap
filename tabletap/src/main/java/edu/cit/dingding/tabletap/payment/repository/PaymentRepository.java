package edu.cit.dingding.tabletap.payment.repository;

import edu.cit.dingding.tabletap.payment.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    List<Payment> findByReservationReservationIdOrderByPaymentIdDesc(UUID reservationId);
    Optional<Payment> findByPaymongoReference(String reference);
}
