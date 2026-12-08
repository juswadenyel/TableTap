package edu.cit.dingding.tabletap.reservation.dto;

import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;

public record ReservationResponse(UUID reservationId, UUID tableId, String tableNumber,
        LocalDate date, LocalTime time, LocalTime endTime, int partySize, String status,
        String paymentStatus, String paymentUrl, String paymentMessage) {
    public static ReservationResponse from(Reservation r, Payment payment) {
        boolean cancelled = r.getStatus() == ReservationStatus.CANCELLED;
        Payment visiblePayment = cancelled ? null : payment;
        String reservationStatus = r.getStatus() == ReservationStatus.BOOKED && Boolean.FALSE.equals(r.getOwnerAccepted())
                ? "PENDING_CONFIRMATION" : r.getStatus().name();
        String paymentStatus = visiblePayment == null ? "NOT_REQUIRED" : visiblePayment.getStatus().name();
        String paymentUrl = visiblePayment == null ? null : visiblePayment.getCheckoutUrl();
        String paymentMessage = visiblePayment != null && visiblePayment.getStatus() == PaymentStatus.PENDING
                && (paymentUrl == null || paymentUrl.isBlank())
                ? "Checkout is temporarily unavailable. Your reservation is saved. Retry payment from My Reservations after the restaurant accepts it."
                : null;
        return new ReservationResponse(r.getReservationId(), r.getTable().getTableId(),
                r.getTable().getTableNumber(), r.getReservationDate(), r.getStartTime(),
                r.getEndTime(), r.getPartySize(), reservationStatus, paymentStatus, paymentUrl, paymentMessage);
    }
}
