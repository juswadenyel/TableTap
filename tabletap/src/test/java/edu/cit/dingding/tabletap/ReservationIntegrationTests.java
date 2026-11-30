package edu.cit.dingding.tabletap;

import com.jayway.jsonpath.JsonPath;
import edu.cit.dingding.tabletap.auth.service.TokenService;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.reservation.dto.ReservationRequest;
import edu.cit.dingding.tabletap.reservation.model.ReservationStatus;
import edu.cit.dingding.tabletap.reservation.service.ReservationService;
import edu.cit.dingding.tabletap.user.model.Role;
import edu.cit.dingding.tabletap.user.model.User;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ReservationIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserService userService;
    @Autowired private TokenService tokenService;
    @Autowired private FloorPlanRepository plans;
    @Autowired private RestaurantTableRepository tables;
    @Autowired private ReservationService reservationService;
    private User dinerA, dinerB;
    private String tokenA, tokenB;
    private RestaurantTable table;
    private LocalDate date;

    @BeforeEach void setup() {
        String suffix = UUID.randomUUID().toString();
        dinerA = userService.registerDiner("Diner A", "a-" + suffix + "@example.com", "1234567", "password123");
        dinerB = userService.registerDiner("Diner B", "b-" + suffix + "@example.com", "1234567", "password123");
        tokenA = tokenService.createToken(dinerA); tokenB = tokenService.createToken(dinerB);
        FloorPlan plan = new FloorPlan(); plan.setName("Test floor " + suffix); plans.save(plan);
        table = new RestaurantTable(); table.setFloorPlan(plan); table.setTableNumber("T-" + suffix.substring(0, 6)); table.setCapacity(4); tables.save(table);
        date = LocalDate.now().plusDays(2);
    }

    private String body(LocalDate d, LocalTime t, int size) { return "{\"date\":\"" + d + "\",\"time\":\"" + t + "\",\"partySize\":" + size + ",\"tableId\":\"" + table.getTableId() + "\"}"; }
    private MvcResult book(String token, LocalDate d, LocalTime t, int size) throws Exception { return mvc.perform(post("/api/reservations").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body(d,t,size))).andReturn(); }

    @Test void availabilityFiltersCapacityAndOverlappingBookings() throws Exception {
        mvc.perform(get("/api/availability").header("Authorization", "Bearer " + tokenA).param("date", date.toString()).param("time", "18:00").param("partySize", "5"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        assertEquals(201, book(tokenA, date, LocalTime.of(18,0), 4).getResponse().getStatus());
        mvc.perform(get("/api/availability").header("Authorization", "Bearer " + tokenA).param("date", date.toString()).param("time", "19:00").param("partySize", "2"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/availability").header("Authorization", "Bearer " + tokenA).param("date", date.toString()).param("time", "19:30").param("partySize", "2"))
                .andExpect(jsonPath("$[0].tableId").value(table.getTableId().toString()));
    }

    @Test void rejectsPastDateAndOverlappingOrTooLargeBooking() throws Exception {
        assertEquals(400, book(tokenA, LocalDate.now().minusDays(1), LocalTime.of(18,0), 2).getResponse().getStatus());
        assertEquals(400, book(tokenA, date, LocalTime.of(18,0), 5).getResponse().getStatus());
        assertEquals(201, book(tokenA, date, LocalTime.of(18,0), 2).getResponse().getStatus());
        MvcResult duplicate = book(tokenB, date, LocalTime.of(19,0), 2);
        assertEquals(409, duplicate.getResponse().getStatus());
        assertTrue(duplicate.getResponse().getContentAsString().contains("Table is no longer available"));
    }

    @Test void dinerOwnershipModifyCancelAndCancelReleasesTable() throws Exception {
        var created = book(tokenA, date, LocalTime.of(18,0), 2);
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.reservationId");
        mvc.perform(get("/api/reservations/me").header("Authorization", "Bearer " + tokenA)).andExpect(status().isOk()).andExpect(jsonPath("$[0].reservationId").value(id));
        mvc.perform(put("/api/reservations/" + id).header("Authorization", "Bearer " + tokenB).contentType(MediaType.APPLICATION_JSON).content(body(date,LocalTime.of(20,0),2))).andExpect(status().isForbidden());
        mvc.perform(put("/api/reservations/" + id).header("Authorization", "Bearer " + tokenA).contentType(MediaType.APPLICATION_JSON).content(body(date,LocalTime.of(19,0),2))).andExpect(status().isOk());
        mvc.perform(post("/api/reservations/" + id + "/cancel").header("Authorization", "Bearer " + tokenB)).andExpect(status().isForbidden());
        mvc.perform(post("/api/reservations/" + id + "/cancel").header("Authorization", "Bearer " + tokenA)).andExpect(status().isNoContent());
        assertEquals(201, book(tokenB, date, LocalTime.of(19,0), 2).getResponse().getStatus());
    }

    @Test void onlyOneSimultaneousRequestCanBookTable() throws Exception {
        var pool = Executors.newFixedThreadPool(2); var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try {
            var first = pool.submit(() -> attempt(ready, start, dinerA.getUserId()));
            var second = pool.submit(() -> attempt(ready, start, dinerB.getUserId()));
            ready.await(); start.countDown();
            int successes = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
            assertEquals(1, successes);
        } finally { pool.shutdownNow(); }
    }

    private boolean attempt(CountDownLatch ready, CountDownLatch start, UUID user) {
        ready.countDown(); try { start.await(); reservationService.create(user, new ReservationRequest(date, LocalTime.of(18,0), 2, table.getTableId())); return true; }
        catch (org.springframework.web.server.ResponseStatusException expected) { assertEquals(409, expected.getStatusCode().value()); return false; }
        catch (Exception exception) { throw new RuntimeException(exception); }
    }
}
