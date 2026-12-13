package edu.cit.dingding.tabletap;

import com.jayway.jsonpath.JsonPath;
import edu.cit.dingding.tabletap.auth.service.TokenService;
import edu.cit.dingding.tabletap.floorplan.model.FloorPlan;
import edu.cit.dingding.tabletap.floorplan.model.RestaurantTable;
import edu.cit.dingding.tabletap.floorplan.repository.FloorPlanRepository;
import edu.cit.dingding.tabletap.floorplan.repository.RestaurantTableRepository;
import edu.cit.dingding.tabletap.notification.model.NotificationStatus;
import edu.cit.dingding.tabletap.notification.repository.EmailNotificationRepository;
import edu.cit.dingding.tabletap.notification.service.ResendClient;
import edu.cit.dingding.tabletap.restaurant.model.Restaurant;
import edu.cit.dingding.tabletap.restaurant.repository.RestaurantRepository;
import edu.cit.dingding.tabletap.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.resend.api-key=test-resend-key") @AutoConfigureMockMvc
class NotificationIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserService users;
    @Autowired private TokenService tokens;
    @Autowired private FloorPlanRepository plans;
    @Autowired private RestaurantTableRepository tables;
    @Autowired private RestaurantRepository restaurants;
    @Autowired private EmailNotificationRepository notifications;
    @MockitoBean private ResendClient resend;
    private String token;
    private UUID tableId;

    @BeforeEach void setup() {
        String suffix = UUID.randomUUID().toString();
        var diner = users.registerDiner("Mail Test", "mail-" + suffix + "@example.com", "1234567", "password123"); token = tokens.createToken(diner);
        Restaurant restaurant = new Restaurant(); restaurant.setOwner(diner); restaurant.setName("Mail Restaurant " + suffix); restaurant.setAddress("Mail Test Address"); restaurant = restaurants.save(restaurant);
        FloorPlan plan = new FloorPlan(); plan.setName("Mail floor " + suffix); plan.setRestaurant(restaurant); plans.save(plan);
        RestaurantTable table = new RestaurantTable(); table.setFloorPlan(plan); table.setTableNumber("M-" + suffix.substring(0, 5)); table.setCapacity(4); tables.save(table); tableId = table.getTableId();
        doThrow(new RuntimeException("simulated provider failure")).when(resend).send(anyString(), anyString(), anyString());
    }

    @Test void providerFailureDoesNotRollbackBookingAndIsRecorded() throws Exception {
        String body = "{\"date\":\"" + LocalDate.now().plusDays(4) + "\",\"time\":\"18:00\",\"partySize\":2,\"tableId\":\"" + tableId + "\"}";
        var result = mvc.perform(post("/api/reservations").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn();
        UUID id = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.reservationId"));
        var record = notifications.findByReservationReservationId(id).get(0);
        assertEquals(NotificationStatus.FAILED, record.getStatus());

        org.mockito.ArgumentCaptor<String> emailBody = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(resend).send(anyString(), anyString(), emailBody.capture());
        assertTrue(emailBody.getValue().contains("Mail Restaurant"));
        assertTrue(emailBody.getValue().contains("2 guests"));
    }
}
