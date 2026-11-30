package edu.cit.dingding.tabletap.dashboard.controller;

import edu.cit.dingding.tabletap.dashboard.dto.DashboardResponse;
import edu.cit.dingding.tabletap.user.model.Role;
import edu.cit.dingding.tabletap.user.service.UserService;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {
    private final UserService userService;
    private final ReservationRepository reservations;
    private final RestaurantTableRepository tables;

    public DashboardController(UserService userService, ReservationRepository reservations, RestaurantTableRepository tables) { this.userService = userService; this.reservations = reservations; this.tables = tables; }

    @GetMapping("/diner")
    public DashboardResponse diner(@AuthenticationPrincipal Jwt jwt) { return response(jwt, Role.DINER); }

    @GetMapping("/staff")
    public DashboardResponse staff(@AuthenticationPrincipal Jwt jwt) { return response(jwt, Role.STAFF); }

    @GetMapping("/owner")
    public DashboardResponse owner(@AuthenticationPrincipal Jwt jwt) { return response(jwt, Role.OWNER); }

    private DashboardResponse response(Jwt jwt, Role role) {
        var user = userService.findById(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        List<String> features = switch (role) {
            case DINER -> List.of("Browse restaurants", "Manage reservations", "View dining history");
            case STAFF -> List.of("Manage reservations", "View floor plan", "Update table status");
            case OWNER -> List.of("Manage floor plans", "Manage tables", "View restaurant operations");
            case ADMIN -> List.of("Review restaurant applications", "Approve restaurant owners");
        };
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Manila"));
        Map<String, Long> metrics = switch (role) {
            case DINER -> Map.of("upcomingReservations", reservations.countUpcomingForDiner(user.getUserId(), ReservationStatus.BOOKED, today, LocalTime.now(java.time.ZoneId.of("Asia/Manila"))));
            case STAFF -> Map.of("todayReservations", reservations.countByReservationDateAndStatusIn(today, List.of(ReservationStatus.BOOKED, ReservationStatus.SEATED)),
                    "todayCovers", reservations.findByReservationDateAndStatusIn(today, List.of(ReservationStatus.BOOKED, ReservationStatus.SEATED)).stream().mapToLong(r -> r.getPartySize()).sum());
            case OWNER -> {
                var todays = reservations.findByReservationDateAndStatusIn(today, List.of(ReservationStatus.BOOKED, ReservationStatus.SEATED));
                long active = tables.findByActiveTrue().size();
                long inUse = todays.stream().map(r -> r.getTable().getTableId()).distinct().count();
                yield Map.of("activeTables", active, "todayReservations", (long) todays.size(),
                        "tableUtilizationPercent", active == 0 ? 0L : inUse * 100 / active);
            }
            case ADMIN -> Map.of("pendingApplications", 0L);
        };
        return new DashboardResponse(role.name(), "Welcome, " + user.getFullName(), user.getFullName(), features, metrics);
    }
}
