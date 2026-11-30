package edu.cit.dingding.tabletap.reservation.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;

public record ReservationUpdateRequest(@NotNull LocalDate date, @NotNull LocalTime time,
                                       @Min(1) int partySize) {}
