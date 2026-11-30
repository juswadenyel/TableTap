package edu.cit.dingding.tabletap.reservation.dto;

import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import edu.cit.dingding.tabletap.payment.model.Payment;

public record ReservationResponse(UUID reservationId, UUID tableId, String tableNumber,
        LocalDate date, LocalTime time, LocalTime endTime, int partySize, String status,
        String paymentStatus, String paymentUrl) {
    public static ReservationResponse from(Reservation r, Payment payment) {
        return new ReservationResponse(r.getReservationId(), r.getTable().getTableId(),
                r.getTable().getTableNumber(), r.getReservationDate(), r.getStartTime(),
                r.getEndTime(), r.getPartySize(), r.getStatus() == ReservationStatus.BOOKED && Boolean.FALSE.equals(r.getOwnerAccepted()) ? "PENDING_CONFIRMATION" : r.getStatus().name(), payment == null ? "NOT_REQUIRED" : payment.getStatus().name(),
                payment == null ? null : payment.getCheckoutUrl());
    }
}
