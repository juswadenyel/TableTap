package edu.cit.dingding.tabletap;

import com.jayway.jsonpath.JsonPath;
import edu.cit.dingding.tabletap.auth.service.TokenService;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.restaurant.model.Restaurant;
import edu.cit.dingding.tabletap.restaurant.repository.RestaurantRepository;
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
    @Autowired private RestaurantRepository restaurants;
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

    private String body(LocalDate d, LocalTime t, int size) { return body(d, t, size, table.getTableId()); }
    private String body(LocalDate d, LocalTime t, int size, UUID tableId) { return "{\"date\":\"" + d + "\",\"time\":\"" + t + "\",\"partySize\":" + size + ",\"tableId\":\"" + tableId + "\"}"; }
    private String updateBody(LocalDate d, LocalTime t, int size) { return "{\"date\":\"" + d + "\",\"time\":\"" + t + "\",\"partySize\":" + size + "}"; }
    private MvcResult book(String token, LocalDate d, LocalTime t, int size) throws Exception { return mvc.perform(post("/api/reservations").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body(d,t,size))).andReturn(); }

    @Test void availabilityFiltersCapacityAndOverlappingBookings() throws Exception {
        assertTableAvailability(LocalTime.of(18,0), 5, false);
        assertEquals(201, book(tokenA, date, LocalTime.of(18,0), 4).getResponse().getStatus());
        assertTableAvailability(LocalTime.of(19,0), 2, false);
        assertTableAvailability(LocalTime.of(19,30), 2, true);
    }

    private void assertTableAvailability(LocalTime time, int size, boolean expected) throws Exception {
        var result = mvc.perform(get("/api/availability").header("Authorization", "Bearer " + tokenA)
                .param("date", date.toString()).param("time", time.toString()).param("partySize", String.valueOf(size)))
                .andExpect(status().isOk()).andReturn();
        java.util.List<String> ids = JsonPath.read(result.getResponse().getContentAsString(), "$[*].tableId");
        assertEquals(expected, ids.contains(table.getTableId().toString()));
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
        mvc.perform(get("/api/reservations/me").header("Authorization", "Bearer " + tokenB)).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(put("/api/reservations/" + id).header("Authorization", "Bearer " + tokenB).contentType(MediaType.APPLICATION_JSON).content(updateBody(date,LocalTime.of(20,0),2))).andExpect(status().isForbidden());
        mvc.perform(put("/api/reservations/" + id).header("Authorization", "Bearer " + tokenA).contentType(MediaType.APPLICATION_JSON).content(updateBody(date,LocalTime.of(19,0),2))).andExpect(status().isOk());
        mvc.perform(post("/api/reservations/" + id + "/cancel").header("Authorization", "Bearer " + tokenB)).andExpect(status().isForbidden());
        mvc.perform(post("/api/reservations/" + id + "/cancel").header("Authorization", "Bearer " + tokenA)).andExpect(status().isNoContent());
        assertEquals(201, book(tokenB, date, LocalTime.of(19,0), 2).getResponse().getStatus());
    }

    @Test void staffTransitionsAreValidatedAndDinerCannotUseOperationsEndpoint() throws Exception {
        var created = book(tokenA, date, LocalTime.of(18,0), 2);
        String id = JsonPath.read(created.getResponse().getContentAsString(), "$.reservationId");
        User staff = userService.createWithRole("Staff", "staff-" + UUID.randomUUID() + "@example.com", "password123", Role.STAFF);
        String staffToken = tokenService.createToken(staff);
        mvc.perform(get("/api/reservations").param("date", date.toString()).header("Authorization", "Bearer " + tokenA)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/reservations/" + id + "/status").header("Authorization", "Bearer " + staffToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/reservations/" + id + "/status").header("Authorization", "Bearer " + staffToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"BOOKED\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/reservations/" + id + "/status").header("Authorization", "Bearer " + staffToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SEATED\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SEATED"));
        mvc.perform(patch("/api/reservations/" + id + "/status").header("Authorization", "Bearer " + staffToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/reservations/" + id + "/status").header("Authorization", "Bearer " + staffToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"NO_SHOW\"}")).andExpect(status().isConflict());
        mvc.perform(post("/api/tables").header("Authorization", "Bearer " + staffToken).contentType(MediaType.APPLICATION_JSON).content("{}" )).andExpect(status().isForbidden());
    }

    @Test void ownerDailyReservationsAreLimitedToTheirRestaurantWhileStaffCanSeeAll() throws Exception {
        User ownerA = userService.createWithRole("Owner A", "owner-a-" + UUID.randomUUID() + "@example.com", "password123", Role.OWNER);
        User ownerB = userService.createWithRole("Owner B", "owner-b-" + UUID.randomUUID() + "@example.com", "password123", Role.OWNER);
        Restaurant restaurantA = new Restaurant(); restaurantA.setOwner(ownerA); restaurantA.setName("Restaurant A"); restaurantA.setAddress("Address A"); restaurants.save(restaurantA);
        Restaurant restaurantB = new Restaurant(); restaurantB.setOwner(ownerB); restaurantB.setName("Restaurant B"); restaurantB.setAddress("Address B"); restaurants.save(restaurantB);

        FloorPlan planA = table.getFloorPlan(); planA.setRestaurant(restaurantA); plans.save(planA);
        FloorPlan planB = new FloorPlan(); planB.setName("Other owner floor"); planB.setRestaurant(restaurantB); plans.save(planB);
        RestaurantTable otherTable = new RestaurantTable(); otherTable.setFloorPlan(planB); otherTable.setTableNumber("Other table"); otherTable.setCapacity(4); tables.save(otherTable);

        String ownerTokenA = tokenService.createToken(ownerA);
        String ownerTokenB = tokenService.createToken(ownerB);
        String staffToken = tokenService.createToken(userService.createWithRole("Staff", "daily-staff-" + UUID.randomUUID() + "@example.com", "password123", Role.STAFF));
        MvcResult bookingA = book(tokenA, date, LocalTime.of(18, 0), 2);
        MvcResult bookingB = mvc.perform(post("/api/reservations").header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON).content(body(date, LocalTime.of(18, 0), 2, otherTable.getTableId())))
                .andExpect(status().isCreated()).andReturn();
        String reservationA = JsonPath.read(bookingA.getResponse().getContentAsString(), "$.reservationId");
        String reservationB = JsonPath.read(bookingB.getResponse().getContentAsString(), "$.reservationId");
        assertEquals(restaurantA.getId().toString(), JsonPath.read(bookingA.getResponse().getContentAsString(), "$.restaurantId"));
        assertEquals("Restaurant A", JsonPath.read(bookingA.getResponse().getContentAsString(), "$.restaurantName"));
        MvcResult dinerReservations = mvc.perform(get("/api/reservations/me").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk()).andReturn();
        assertEquals("Restaurant A", JsonPath.read(dinerReservations.getResponse().getContentAsString(), "$[0].restaurantName"));

        MvcResult ownerAList = mvc.perform(get("/api/reservations").param("date", date.toString()).header("Authorization", "Bearer " + ownerTokenA))
                .andExpect(status().isOk()).andReturn();
        java.util.List<String> ownerAIds = JsonPath.read(ownerAList.getResponse().getContentAsString(), "$[*].reservationId");
        assertEquals(java.util.List.of(reservationA), ownerAIds);

        MvcResult ownerBList = mvc.perform(get("/api/reservations").param("date", date.toString()).header("Authorization", "Bearer " + ownerTokenB))
                .andExpect(status().isOk()).andReturn();
        java.util.List<String> ownerBIds = JsonPath.read(ownerBList.getResponse().getContentAsString(), "$[*].reservationId");
        assertEquals(java.util.List.of(reservationB), ownerBIds);

        MvcResult staffList = mvc.perform(get("/api/reservations").param("date", date.toString()).header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk()).andReturn();
        java.util.List<String> staffIds = JsonPath.read(staffList.getResponse().getContentAsString(), "$[*].reservationId");
        assertTrue(staffIds.contains(reservationA));
        assertTrue(staffIds.contains(reservationB));
    }

    @Test void ownerCanDeleteOnlyEmptyFloorPlansTheyOwn() throws Exception {
        User ownerA = userService.createWithRole("Floor Owner A", "floor-owner-a-" + UUID.randomUUID() + "@example.com", "password123", Role.OWNER);
        User ownerB = userService.createWithRole("Floor Owner B", "floor-owner-b-" + UUID.randomUUID() + "@example.com", "password123", Role.OWNER);
        Restaurant restaurantA = new Restaurant(); restaurantA.setOwner(ownerA); restaurantA.setName("Floor Restaurant A"); restaurantA.setAddress("Address A"); restaurants.save(restaurantA);
        Restaurant restaurantB = new Restaurant(); restaurantB.setOwner(ownerB); restaurantB.setName("Floor Restaurant B"); restaurantB.setAddress("Address B"); restaurants.save(restaurantB);
        String ownerTokenA = tokenService.createToken(ownerA);

        FloorPlan emptyPlan = new FloorPlan(); emptyPlan.setName("Duplicate dining room"); emptyPlan.setRestaurant(restaurantA); plans.save(emptyPlan);
        mvc.perform(delete("/api/floor-plans/" + emptyPlan.getFloorPlanId()).header("Authorization", "Bearer " + ownerTokenA))
                .andExpect(status().isNoContent());
        assertFalse(plans.existsById(emptyPlan.getFloorPlanId()));

        FloorPlan planWithTable = new FloorPlan(); planWithTable.setName("Dining room with a table"); planWithTable.setRestaurant(restaurantA); plans.save(planWithTable);
        RestaurantTable existingTable = new RestaurantTable(); existingTable.setFloorPlan(planWithTable); existingTable.setTableNumber("Keep this table"); existingTable.setCapacity(4); tables.save(existingTable);
        mvc.perform(delete("/api/floor-plans/" + planWithTable.getFloorPlanId()).header("Authorization", "Bearer " + ownerTokenA))
                .andExpect(status().isConflict());
        assertTrue(plans.existsById(planWithTable.getFloorPlanId()));

        FloorPlan otherOwnersPlan = new FloorPlan(); otherOwnersPlan.setName("Other owner's dining room"); otherOwnersPlan.setRestaurant(restaurantB); plans.save(otherOwnersPlan);
        mvc.perform(delete("/api/floor-plans/" + otherOwnersPlan.getFloorPlanId()).header("Authorization", "Bearer " + ownerTokenA))
                .andExpect(status().isForbidden());
        assertTrue(plans.existsById(otherOwnersPlan.getFloorPlanId()));
    }

    @Test void ownerCannotDeactivateTableWithFutureBookingButCanAfterCancellation() throws Exception {
        User owner = userService.createWithRole("Owner", "owner-" + UUID.randomUUID() + "@example.com", "password123", Role.OWNER);
        String ownerToken = tokenService.createToken(owner);
        var booking = book(tokenA, date, LocalTime.of(18,0), 2);
        assertEquals(201, booking.getResponse().getStatus());
        mvc.perform(delete("/api/tables/" + table.getTableId()).header("Authorization", "Bearer " + ownerToken)).andExpect(status().isConflict());
        mvc.perform(delete("/api/tables/" + table.getTableId()).header("Authorization", "Bearer " + tokenB)).andExpect(status().isForbidden());
        String reservationId = JsonPath.read(booking.getResponse().getContentAsString(), "$.reservationId");
        mvc.perform(post("/api/reservations/" + reservationId + "/cancel").header("Authorization", "Bearer " + tokenA)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/tables/" + table.getTableId()).header("Authorization", "Bearer " + ownerToken)).andExpect(status().isNoContent());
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
