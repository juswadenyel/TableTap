package edu.cit.dingding.tabletap.reservation.dto;

import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import edu.cit.dingding.tabletap.payment.model.Payment;

public record ReservationResponse(UUID reservationId, UUID tableId, String tableNumber,
        LocalDate date, LocalTime time, LocalTime endTime, int partySize, ReservationStatus status,
        String paymentStatus, String paymentUrl) {
    public static ReservationResponse from(Reservation r, Payment payment) {
        return new ReservationResponse(r.getReservationId(), r.getTable().getTableId(),
                r.getTable().getTableNumber(), r.getReservationDate(), r.getStartTime(),
                r.getEndTime(), r.getPartySize(), r.getStatus(), payment == null ? "PENDING" : payment.getStatus().name(),
                payment == null ? null : payment.getCheckoutUrl());
    }
}
