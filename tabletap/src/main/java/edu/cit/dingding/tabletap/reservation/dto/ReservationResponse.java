package edu.cit.dingding.tabletap.reservation.dto;

import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record ReservationResponse(UUID reservationId, UUID tableId, String tableNumber,
        LocalDate date, LocalTime time, LocalTime endTime, int partySize, String status,
        String paymentStatus, String paymentUrl, String paymentMessage) {
    public static ReservationResponse from(Reservation r, Payment payment) {
        String status = r.getStatus() == ReservationStatus.BOOKED && Boolean.FALSE.equals(r.getOwnerAccepted())
                ? "PENDING_CONFIRMATION"
                : r.getStatus().name();
        String paymentStatus = payment == null ? "NOT_REQUIRED" : payment.getStatus().name();
        String paymentUrl = payment == null ? null : payment.getCheckoutUrl();
        String paymentMessage = payment != null && payment.getStatus() == PaymentStatus.PENDING
                && (paymentUrl == null || paymentUrl.isBlank())
                ? "Deposit checkout could not be created. Please retry payment."
                : null;
        return new ReservationResponse(r.getReservationId(), r.getTable().getTableId(),
                r.getTable().getTableNumber(), r.getReservationDate(), r.getStartTime(),
                r.getEndTime(), r.getPartySize(), status, paymentStatus, paymentUrl, paymentMessage);
    }
}
