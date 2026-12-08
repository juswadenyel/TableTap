package edu.cit.dingding.tabletap;

import edu.cit.dingding.tabletap.auth.service.TokenService;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.reservation.dto.ReservationRequest;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.repository.ReservationRepository;
import edu.cit.dingding.tabletap.reservation.service.ReservationService;
import edu.cit.dingding.tabletap.user.model.Role;
import edu.cit.dingding.tabletap.user.model.User;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc
class ReportIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private TokenService tokens;
    @Autowired private FloorPlanRepository plans;
    @Autowired private RestaurantTableRepository tables;
    @Autowired private ReservationService reservations;
    @Autowired private ReservationRepository reservationRepository;
    private String ownerToken, dinerToken, staffToken;
    private UUID dinerId, tableId;
    private LocalDate date;

    @BeforeEach void setup() {
        String suffix = UUID.randomUUID().toString();
        User owner = users.createWithRole("Owner", "owner-" + suffix + "@example.com", "password123", Role.OWNER);
        User diner = users.registerDiner("Diner", "diner-" + suffix + "@example.com", "1234567", "password123"); dinerId = diner.getUserId();
        User staff = users.createWithRole("Staff", "staff-" + suffix + "@example.com", "password123", Role.STAFF);
        ownerToken = tokens.createToken(owner); dinerToken = tokens.createToken(diner); staffToken = tokens.createToken(staff);
        FloorPlan plan = new FloorPlan(); plan.setName("Report floor " + suffix); plans.save(plan);
        RestaurantTable table = new RestaurantTable(); table.setFloorPlan(plan); table.setTableNumber("R-" + suffix.substring(0, 5)); table.setCapacity(4); tables.save(table); tableId = table.getTableId();
        date = LocalDate.now().plusDays(3);
    }

    @Test void ownerReportCountsBookingsNoShowsAndPeakHours() throws Exception {
        var first = reservations.create(dinerId, new ReservationRequest(date, LocalTime.of(17,0), 2, tableId));
        User secondDiner = users.registerDiner("Second Diner", "second-diner-" + UUID.randomUUID() + "@example.com",
                "1234567", "password123");
        reservations.create(secondDiner.getUserId(), new ReservationRequest(date, LocalTime.of(19,0), 2, tableId));
        reservations.updateStatus(first.reservationId(), ReservationStatus.BOOKED);
        var accepted = reservationRepository.findById(first.reservationId()).orElseThrow();
        LocalDate noShowDate = LocalDate.now(ZoneId.of("Asia/Manila")).minusDays(1);
        accepted.setReservationDate(noShowDate);
        reservationRepository.save(accepted);
        reservations.updateStatus(first.reservationId(), ReservationStatus.NO_SHOW);
        mvc.perform(get("/api/reports/reservations").header("Authorization", "Bearer " + ownerToken).param("from", noShowDate.toString()).param("to", date.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalBookings").value(2)).andExpect(jsonPath("$.noShowRate").value(0.5))
                .andExpect(jsonPath("$.peakHours['17']").value(1)).andExpect(jsonPath("$.peakHours['19']").value(1));
    }

    @Test void reportIsOwnerOnlyAndRejectsReversedDateRange() throws Exception {
        mvc.perform(get("/api/reports/reservations").header("Authorization", "Bearer " + dinerToken).param("from", date.toString()).param("to", date.toString())).andExpect(status().isForbidden());
        mvc.perform(get("/api/reports/reservations").header("Authorization", "Bearer " + staffToken).param("from", date.toString()).param("to", date.toString())).andExpect(status().isForbidden());
        mvc.perform(get("/api/reports/reservations").header("Authorization", "Bearer " + ownerToken).param("from", date.toString()).param("to", LocalDate.now().toString())).andExpect(status().isBadRequest());
    }
}
