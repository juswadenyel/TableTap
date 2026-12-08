package edu.cit.dingding.tabletap.reservation.service;

import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.reservation.dto.ReservationRequest;
import edu.cit.dingding.tabletap.reservation.dto.ReservationResponse;
import edu.cit.dingding.tabletap.reservation.dto.ReservationUpdateRequest;
import edu.cit.dingding.tabletap.reservation.model.Reservation;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import edu.cit.dingding.tabletap.user.model.User;
import edu.cit.dingding.tabletap.user.repository.UserRepository;
import edu.cit.dingding.tabletap.notification.model.NotificationType;
import edu.cit.dingding.tabletap.notification.service.ReservationEvent;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.payment.service.PaymentService;
import edu.cit.dingding.tabletap.payment.model.Payment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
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
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Manila");
    private final ReservationRepository reservations;
    private final RestaurantTableRepository tables;
    private final UserRepository users;
    private final int durationMinutes;
    private final ApplicationEventPublisher events;
    private final PaymentService paymentService;
    private final PaymentRepository payments;
    private final boolean paymentsEnabled;

    public ReservationService(ReservationRepository reservations, RestaurantTableRepository tables,
            UserRepository users, @Value("${app.reservation.duration-minutes:90}") int durationMinutes,
            ApplicationEventPublisher events, PaymentService paymentService, PaymentRepository payments,
            @Value("${app.payment.enabled:false}") boolean paymentsEnabled) {
        this.reservations = reservations; this.tables = tables; this.users = users; this.durationMinutes = durationMinutes; this.events = events; this.paymentService = paymentService; this.payments = payments; this.paymentsEnabled = paymentsEnabled;
    }

    @Transactional(readOnly = true)
    public List<TableOption> availability(LocalDate date, LocalTime time, int partySize) {
        return availability(date, time, partySize, null);
    }

    @Transactional(readOnly = true)
    public List<TableOption> availability(LocalDate date, LocalTime time, int partySize, UUID restaurantId) {
        validateDateTime(date, time); if (partySize < 1) throw bad("Party size must be at least 1");
        LocalTime end = time.plusMinutes(durationMinutes);
        if (!end.isAfter(time)) throw bad("Reservation slot must end before midnight");
        return (restaurantId == null ? tables.findByActiveTrue() : tables.findByFloorPlanRestaurantIdAndActiveTrue(restaurantId)).stream().filter(t -> t.getCapacity() >= partySize)
                .filter(t -> !reservations.existsOverlap(t.getTableId(), date, time, end, ACTIVE, null))
                .sorted(java.util.Comparator.comparingInt(RestaurantTable::getCapacity))
                .map(t -> new TableOption(t.getTableId(), t.getTableNumber(), t.getCapacity())).toList();
    }

    @Transactional
    public ReservationResponse create(UUID userId, ReservationRequest request) {
        validateDateTime(request.date(), request.time());
        User user = users.findByIdForUpdate(userId).orElseThrow(() -> notFound("User not found"));
        if (reservations.existsByUserUserIdAndStatusIn(userId, ACTIVE)) {
            throw conflict("You already have an active reservation. Cancel or complete it before booking another.");
        }
        RestaurantTable table = tables.findByIdForUpdate(request.tableId()).orElseThrow(() -> notFound("Table not found"));
        validateTable(table, request.partySize()); LocalTime end = request.time().plusMinutes(durationMinutes); if (!end.isAfter(request.time())) throw bad("Reservation slot must end before midnight");
        if (reservations.existsOverlap(table.getTableId(), request.date(), request.time(), end, ACTIVE, null)) throw conflict("Table is no longer available");
        Reservation r = new Reservation(); r.setUser(user); r.setTable(table); r.setOwnerAccepted(false); r.setReservationDate(request.date());
        r.setStartTime(request.time()); r.setEndTime(end); r.setPartySize(request.partySize()); r = reservations.save(r);
        Payment payment = paymentsEnabled ? paymentService.createDeposit(r) : null;
        events.publishEvent(new ReservationEvent(r.getReservationId(), NotificationType.CONFIRMATION)); return ReservationResponse.from(r, payment);
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> mine(UUID userId) { return reservations.findByUserUserIdOrderByReservationDateDescStartTimeDesc(userId).stream().map(this::response).toList(); }

    @Transactional
    public ReservationResponse retryDeposit(UUID userId, UUID id) {
        if (!paymentsEnabled) throw conflict("Online deposits are currently disabled");
        Reservation reservation = owned(userId, id);
        if (reservation.getStatus() != ReservationStatus.BOOKED || !Boolean.TRUE.equals(reservation.getOwnerAccepted())) throw conflict("Only accepted reservations can be paid");
        if (!LocalDateTime.of(reservation.getReservationDate(), reservation.getStartTime()).isAfter(LocalDateTime.now(BUSINESS_ZONE))) throw conflict("This reservation has already started");
        Payment latest = payments.findByReservationReservationIdOrderByPaymentIdDesc(id).stream().findFirst().orElse(null);
        if (latest != null && latest.getStatus() == edu.cit.dingding.tabletap.payment.model.PaymentStatus.PAID) throw conflict("This deposit has already been paid");
        // An existing hosted checkout can safely be reopened to retry with another method.
        if (latest != null && latest.getStatus() == edu.cit.dingding.tabletap.payment.model.PaymentStatus.PENDING
                && latest.getCheckoutUrl() != null && !latest.getCheckoutUrl().isBlank()) {
            return ReservationResponse.from(reservation, latest);
        }
        Payment retry = paymentService.createDeposit(reservation);
        return ReservationResponse.from(reservation, retry);
    }

    @Transactional
    public ReservationResponse modify(UUID userId, UUID id, ReservationUpdateRequest request) {
        validateDateTime(request.date(), request.time()); Reservation r = owned(userId, id);
        if (r.getStatus() != ReservationStatus.BOOKED) throw conflict("Only upcoming reservations can be modified");
        RestaurantTable table = tables.findByIdForUpdate(r.getTable().getTableId()).orElseThrow(() -> notFound("Table not found")); validateTable(table, request.partySize());
        LocalTime end = request.time().plusMinutes(durationMinutes); if (!end.isAfter(request.time())) throw bad("Reservation slot must end before midnight");
        if (reservations.existsOverlap(table.getTableId(), request.date(), request.time(), end, ACTIVE, id)) throw conflict("Table is no longer available");
        r.setTable(table); r.setReservationDate(request.date()); r.setStartTime(request.time()); r.setEndTime(end); r.setPartySize(request.partySize()); r.setUpdatedAt(LocalDateTime.now());
        r = reservations.save(r); events.publishEvent(new ReservationEvent(r.getReservationId(), NotificationType.CHANGE_NOTICE)); return response(r);
    }

    @Transactional
    public void cancel(UUID userId, UUID id) {
        Reservation r = owned(userId, id);
        if (r.getStatus() != ReservationStatus.BOOKED) throw conflict("Only upcoming reservations can be cancelled");
        if (!LocalDateTime.of(r.getReservationDate(), r.getStartTime()).isAfter(LocalDateTime.now(BUSINESS_ZONE))) throw conflict("Reservation can only be cancelled before its start time");
        r.setStatus(ReservationStatus.CANCELLED); r.setUpdatedAt(LocalDateTime.now());
        events.publishEvent(new ReservationEvent(r.getReservationId(), NotificationType.CHANGE_NOTICE));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> daily(LocalDate date) { return reservations.findByReservationDateOrderByStartTimeAsc(date).stream().map(this::response).toList(); }

    @Transactional
    public ReservationResponse updateStatus(UUID id, ReservationStatus target) {
        Reservation r = reservations.findById(id).orElseThrow(() -> notFound("Reservation not found")); boolean awaitingAcceptance = awaitingAcceptance(r); boolean valid =
                (awaitingAcceptance && (target == ReservationStatus.BOOKED || target == ReservationStatus.CANCELLED)) ||
                (!awaitingAcceptance && r.getStatus() == ReservationStatus.BOOKED && (target == ReservationStatus.SEATED || target == ReservationStatus.NO_SHOW || target == ReservationStatus.CANCELLED)) ||
                (r.getStatus() == ReservationStatus.SEATED && target == ReservationStatus.COMPLETED);
        if (!valid) throw conflict("Invalid reservation status transition");
        LocalDateTime startsAt = LocalDateTime.of(r.getReservationDate(), r.getStartTime());
        if (target == ReservationStatus.NO_SHOW && startsAt.plusMinutes(20).isAfter(LocalDateTime.now(BUSINESS_ZONE))) throw conflict("A diner can only be marked no-show 20 minutes after the reservation time");
        if (awaitingAcceptance && target == ReservationStatus.BOOKED) r.setOwnerAccepted(true);
        if (awaitingAcceptance && target == ReservationStatus.CANCELLED) r.setOwnerAccepted(false);
        if (target == ReservationStatus.SEATED && !startsAt.plusMinutes(20).isAfter(LocalDateTime.now(BUSINESS_ZONE))) throw conflict("The 20-minute arrival window has passed; this reservation is being marked no-show");
        if (awaitingAcceptance && target == ReservationStatus.BOOKED && !startsAt.isAfter(LocalDateTime.now(BUSINESS_ZONE))) throw conflict("This reservation request has already started");
        r.setStatus(target); r.setUpdatedAt(LocalDateTime.now(BUSINESS_ZONE));
        if (target == ReservationStatus.BOOKED || target == ReservationStatus.CANCELLED) events.publishEvent(new ReservationEvent(r.getReservationId(), NotificationType.CHANGE_NOTICE));
        return response(r);
    }

    @Transactional
    public int markNoShowsDue() {
        LocalDateTime cutoff = LocalDateTime.now(BUSINESS_ZONE).minusMinutes(20);
        List<Reservation> due = reservations.findNoShowCandidates(ReservationStatus.BOOKED, cutoff.toLocalDate(), cutoff.toLocalTime());
        due.forEach(r -> { r.setStatus(ReservationStatus.NO_SHOW); r.setUpdatedAt(LocalDateTime.now(BUSINESS_ZONE)); });
        reservations.saveAll(due);
        return due.size();
    }

    private boolean awaitingAcceptance(Reservation reservation) {
        return reservation.getStatus() == ReservationStatus.BOOKED && Boolean.FALSE.equals(reservation.getOwnerAccepted());
    }

    @Transactional(readOnly = true)
    public List<TableOption> availabilityForFloorPlan(LocalDate date, LocalTime time, int partySize, UUID restaurantId) {
        return availability(date, time, partySize, restaurantId);
    }

    private ReservationResponse response(Reservation reservation) {
        return ReservationResponse.from(reservation, payments.findByReservationReservationIdOrderByPaymentIdDesc(reservation.getReservationId()).stream().findFirst().orElse(null));
    }

    public long countToday() { return reservations.countByReservationDateAndStatusIn(LocalDate.now(BUSINESS_ZONE), ACTIVE); }
    public int coversToday() { return reservations.findByReservationDateAndStatusIn(LocalDate.now(BUSINESS_ZONE), ACTIVE).stream().mapToInt(Reservation::getPartySize).sum(); }
    private Reservation owned(UUID userId, UUID id) { Reservation r = reservations.findById(id).orElseThrow(() -> notFound("Reservation not found")); if (!r.getUser().getUserId().equals(userId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Reservation does not belong to this diner"); return r; }
    private void validateTable(RestaurantTable table, int partySize) { if (!table.isActive()) throw conflict("Table is inactive"); if (partySize < 1 || table.getCapacity() < partySize) throw bad("Table capacity does not fit the party size"); }
    private void validateDateTime(LocalDate date, LocalTime time) { LocalDate today = LocalDate.now(BUSINESS_ZONE); LocalTime now = LocalTime.now(BUSINESS_ZONE); if (date.isBefore(today) || (date.equals(today) && !time.isAfter(now))) throw bad("Reservation date and time must be in the future"); }
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private ResponseStatusException notFound(String message) { return new ResponseStatusException(HttpStatus.NOT_FOUND, message); }
    public record TableOption(UUID tableId, String tableNumber, int capacity) {}
}
