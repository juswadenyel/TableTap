package edu.cit.dingding.tabletap.reservation.controller;

import edu.cit.dingding.tabletap.reservation.dto.ReservationRequest;
import edu.cit.dingding.tabletap.reservation.dto.ReservationResponse;
import edu.cit.dingding.tabletap.reservation.dto.ReservationUpdateRequest;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.service.ReservationService;
import edu.cit.dingding.tabletap.user.model.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ReservationController {
    private final ReservationService service;
    public ReservationController(ReservationService service) { this.service = service; }

    @GetMapping("/availability")
    public List<ReservationService.TableOption> availability(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime time, @RequestParam int partySize,
            @RequestParam(required = false) UUID restaurantId) {
        return service.availability(date, time, partySize, restaurantId);
    }
    @PostMapping("/reservations") @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReservationRequest request) { return service.create(UUID.fromString(jwt.getSubject()), request); }
    @GetMapping("/reservations/me")
    public List<ReservationResponse> mine(@AuthenticationPrincipal Jwt jwt) { return service.mine(UUID.fromString(jwt.getSubject())); }
    @PostMapping("/reservations/{id}/payment/retry")
    public ReservationResponse retryPayment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) { return service.retryDeposit(UUID.fromString(jwt.getSubject()), id); }
    @PutMapping("/reservations/{id}")
    public ReservationResponse modify(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody ReservationUpdateRequest request) { return service.modify(UUID.fromString(jwt.getSubject()), id, request); }
    @PostMapping("/reservations/{id}/cancel") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) { service.cancel(UUID.fromString(jwt.getSubject()), id); }
    @GetMapping("/reservations")
    public List<ReservationResponse> daily(@AuthenticationPrincipal Jwt jwt, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        String role = jwt.getClaimAsString("role");
        if (Role.OWNER.name().equals(role)) return service.daily(date, UUID.fromString(jwt.getSubject()));
        if (Role.STAFF.name().equals(role)) return service.daily(date, null);
        throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "Forbidden");
    }
    @PatchMapping("/reservations/{id}/status")
    public ReservationResponse updateStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest request) { return service.updateStatus(id, request.status()); }
    public record StatusRequest(@NotNull ReservationStatus status) {}
}
