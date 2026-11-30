package edu.cit.dingding.tabletap.reservation.service;

import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.reservation.dto.ReservationRequest;
import edu.cit.dingding.tabletap.reservation.dto.ReservationResponse;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import edu.cit.dingding.tabletap.user.model.User;
import edu.cit.dingding.tabletap.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.util.List;
import java.util.UUID;

@Service
public class ReservationService {
    private static final List<ReservationStatus> ACTIVE = List.of(ReservationStatus.BOOKED, ReservationStatus.SEATED);
    private final ReservationRepository reservations;
    private final RestaurantTableRepository tables;
    private final UserRepository users;
    private final int durationMinutes;

    public ReservationService(ReservationRepository reservations, RestaurantTableRepository tables,
            UserRepository users, @Value("${app.reservation.duration-minutes:90}") int durationMinutes) {
        this.reservations = reservations; this.tables = tables; this.users = users; this.durationMinutes = durationMinutes;
    }

    @Transactional(readOnly = true)
    public List<TableOption> availability(LocalDate date, LocalTime time, int partySize) {
        validateDateTime(date, time); if (partySize < 1) throw bad("Party size must be at least 1");
        LocalTime end = time.plusMinutes(durationMinutes);
        return tables.findByActiveTrue().stream().filter(t -> t.getCapacity() >= partySize)
                .filter(t -> !reservations.existsOverlap(t.getTableId(), date, time, end, ACTIVE, null))
                .sorted(java.util.Comparator.comparingInt(RestaurantTable::getCapacity))
                .map(t -> new TableOption(t.getTableId(), t.getTableNumber(), t.getCapacity())).toList();
    }

    @Transactional
    public ReservationResponse create(UUID userId, ReservationRequest request) {
        validateDateTime(request.date(), request.time());
        RestaurantTable table = tables.findByIdForUpdate(request.tableId()).orElseThrow(() -> notFound("Table not found"));
        validateTable(table, request.partySize()); LocalTime end = request.time().plusMinutes(durationMinutes);
        if (reservations.existsOverlap(table.getTableId(), request.date(), request.time(), end, ACTIVE, null)) throw conflict("Table is no longer available");
        User user = users.findById(userId).orElseThrow(() -> notFound("User not found"));
        Reservation r = new Reservation(); r.setUser(user); r.setTable(table); r.setReservationDate(request.date());
        r.setStartTime(request.time()); r.setEndTime(end); r.setPartySize(request.partySize()); return ReservationResponse.from(reservations.save(r));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> mine(UUID userId) { return reservations.findByUserUserIdOrderByReservationDateDescStartTimeDesc(userId).stream().map(ReservationResponse::from).toList(); }

    @Transactional
    public ReservationResponse modify(UUID userId, UUID id, ReservationRequest request) {
        validateDateTime(request.date(), request.time()); Reservation r = owned(userId, id);
        if (r.getStatus() != ReservationStatus.BOOKED) throw conflict("Only booked reservations can be modified");
        RestaurantTable table = tables.findByIdForUpdate(request.tableId()).orElseThrow(() -> notFound("Table not found")); validateTable(table, request.partySize());
        LocalTime end = request.time().plusMinutes(durationMinutes);
        if (reservations.existsOverlap(table.getTableId(), request.date(), request.time(), end, ACTIVE, id)) throw conflict("Table is no longer available");
        r.setTable(table); r.setReservationDate(request.date()); r.setStartTime(request.time()); r.setEndTime(end); r.setPartySize(request.partySize()); r.setUpdatedAt(LocalDateTime.now());
        return ReservationResponse.from(reservations.save(r));
    }

    @Transactional
    public void cancel(UUID userId, UUID id) {
        Reservation r = owned(userId, id);
        if (r.getStatus() != ReservationStatus.BOOKED) throw conflict("Only booked reservations can be cancelled");
        if (!LocalDateTime.of(r.getReservationDate(), r.getStartTime()).isAfter(LocalDateTime.now())) throw conflict("Reservation can only be cancelled before its start time");
        r.setStatus(ReservationStatus.CANCELLED); r.setUpdatedAt(LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> daily(LocalDate date) { return reservations.findByReservationDateOrderByStartTimeAsc(date).stream().map(ReservationResponse::from).toList(); }

    @Transactional
    public ReservationResponse updateStatus(UUID id, ReservationStatus target) {
        Reservation r = reservations.findById(id).orElseThrow(() -> notFound("Reservation not found")); boolean valid =
                (r.getStatus() == ReservationStatus.BOOKED && (target == ReservationStatus.SEATED || target == ReservationStatus.NO_SHOW || target == ReservationStatus.CANCELLED)) ||
                (r.getStatus() == ReservationStatus.SEATED && target == ReservationStatus.COMPLETED);
        if (!valid) throw conflict("Invalid reservation status transition");
        r.setStatus(target); r.setUpdatedAt(LocalDateTime.now()); return ReservationResponse.from(r);
    }

    public long countToday() { return reservations.countByReservationDateAndStatusIn(LocalDate.now(), ACTIVE); }
    public int coversToday() { return reservations.findByReservationDateAndStatusIn(LocalDate.now(), ACTIVE).stream().mapToInt(Reservation::getPartySize).sum(); }
    private Reservation owned(UUID userId, UUID id) { Reservation r = reservations.findById(id).orElseThrow(() -> notFound("Reservation not found")); if (!r.getUser().getUserId().equals(userId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Reservation does not belong to this diner"); return r; }
    private void validateTable(RestaurantTable table, int partySize) { if (!table.isActive()) throw conflict("Table is inactive"); if (partySize < 1 || table.getCapacity() < partySize) throw bad("Table capacity does not fit the party size"); }
    private void validateDateTime(LocalDate date, LocalTime time) { if (date.isBefore(LocalDate.now()) || (date.equals(LocalDate.now()) && !time.isAfter(LocalTime.now()))) throw bad("Reservation date and time must be in the future"); }
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private ResponseStatusException notFound(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
    public record TableOption(UUID tableId, String tableNumber, int capacity) {}
}
