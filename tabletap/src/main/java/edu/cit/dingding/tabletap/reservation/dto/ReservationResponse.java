package edu.cit.dingding.tabletap.reservation.dto;

import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record ReservationResponse(UUID reservationId, UUID tableId, String tableNumber,
        LocalDate date, LocalTime time, LocalTime endTime, int partySize, ReservationStatus status,
        String paymentStatus) {
    public static ReservationResponse from(Reservation r) {
        return new ReservationResponse(r.getReservationId(), r.getTable().getTableId(),
                r.getTable().getTableNumber(), r.getReservationDate(), r.getStartTime(),
                r.getEndTime(), r.getPartySize(), r.getStatus(), "N/A");
    }
}
