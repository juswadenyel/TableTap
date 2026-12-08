package edu.cit.dingding.tabletap.reservation.dto;

import edu.cit.dingding.tabletap.payment.model.Payment;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.restaurant.model.Restaurant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record ReservationResponse(UUID reservationId, UUID tableId, String tableNumber,
        UUID restaurantId, String restaurantName, LocalDate date, LocalTime time,
        LocalTime endTime, int partySize, String status,
        String paymentStatus, String paymentUrl, String paymentMessage) {
    public static ReservationResponse from(Reservation r, Payment payment) {
        String status = r.getStatus().name();
        String paymentStatus = payment == null ? "NOT_REQUIRED" : payment.getStatus().name();
        boolean cancelled = r.getStatus() == ReservationStatus.CANCELLED;
        String paymentUrl = payment == null || cancelled ? null : payment.getCheckoutUrl();
        String paymentMessage = !cancelled && payment != null && payment.getStatus() == PaymentStatus.PENDING
                && (paymentUrl == null || paymentUrl.isBlank())
                ? "Deposit checkout could not be created. Please retry payment."
                : null;
        Restaurant restaurant = r.getTable().getFloorPlan().getRestaurant();
        return new ReservationResponse(r.getReservationId(), r.getTable().getTableId(),
                r.getTable().getTableNumber(), restaurant == null ? null : restaurant.getId(),
                restaurant == null ? null : restaurant.getName(), r.getReservationDate(),
                r.getStartTime(), r.getEndTime(), r.getPartySize(), status, paymentStatus,
                paymentUrl, paymentMessage);
    }
}
