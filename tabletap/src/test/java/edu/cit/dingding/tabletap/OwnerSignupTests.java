package edu.cit.dingding.tabletap;

import com.jayway.jsonpath.JsonPath;
import edu.cit.dingding.tabletap.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import edu.cit.dingding.tabletap.auth.service.EmailService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.when;
import org.springframework.web.util.UriComponentsBuilder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"app.seed.admin-email=reviewer@example.com", "app.seed.admin-password=admin-pass-123"})
@AutoConfigureMockMvc
class OwnerSignupTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @MockitoBean private EmailService emailService;

    @Test void ownerApplicantRemainsDinerUntilAdminApproves() throws Exception {
        when(emailService.sendVerification(anyString(), anyString(), anyInt())).thenReturn(true);
        String email = "applicant-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Owner\",\"email\":\"" + email + "\",\"phone\":\"1234567\",\"password\":\"password123\",\"accountType\":\"OWNER\",\"restaurantName\":\"Test Bistro\",\"restaurantAddress\":\"1 Test Street\",\"restaurantDescription\":\"A test restaurant\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("verification link")));
        assertEquals(false, users.findByEmail(email).orElseThrow().getEmailVerified());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("verify your email")));
        ArgumentCaptor<String> link=ArgumentCaptor.forClass(String.class); verify(emailService).sendVerification(eq(email),link.capture(),anyInt()); clearInvocations(emailService);
        String verificationToken=UriComponentsBuilder.fromUriString(link.getValue()).build().getQueryParams().getFirst("token");
        mvc.perform(get("/api/auth/verify-email").param("token",verificationToken)).andExpect(status().isOk());
        assertEquals(true, users.findByEmail(email).orElseThrow().getEmailVerified());
        MvcResult login=mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + email + "\",\"password\":\"password123\"}")).andExpect(status().isOk()).andReturn();
        String token=JsonPath.read(login.getResponse().getContentAsString(),"$.token");
        MvcResult app=mvc.perform(get("/api/restaurant-applications/me").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("PENDING")).andReturn();
        String applicationId=JsonPath.read(app.getResponse().getContentAsString(),"$[0].id");
        mvc.perform(get("/api/dashboard/owner").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());

        MvcResult adminLogin = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"reviewer@example.com\",\"password\":\"admin-pass-123\"}"))
                .andExpect(status().isOk()).andReturn();
        String adminToken = JsonPath.read(adminLogin.getResponse().getContentAsString(), "$.token");
        mvc.perform(patch("/api/admin/restaurant-applications/" + applicationId).header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approve\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        assertEquals("OWNER", users.findByEmail(email).orElseThrow().getRole().name());

        MvcResult ownerLogin = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk()).andReturn();
        String ownerToken = JsonPath.read(ownerLogin.getResponse().getContentAsString(), "$.token");
        String featuredImage = "data:image/jpeg;base64,dGVzdA==";
        MvcResult savedRestaurant = mvc.perform(put("/api/restaurants/mine").header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Test Bistro\",\"address\":\"1 Test Street\",\"description\":\"A test restaurant\",\"featuredImageUrl\":\"" + featuredImage + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.featuredImageUrl").value(featuredImage)).andReturn();
        String restaurantId = JsonPath.read(savedRestaurant.getResponse().getContentAsString(), "$.id");
        mvc.perform(get("/api/restaurants/" + restaurantId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.featuredImageUrl").value(featuredImage));
        MvcResult restaurantList = mvc.perform(get("/api/restaurants")).andExpect(status().isOk()).andReturn();
        String restaurantListJson = restaurantList.getResponse().getContentAsString();
        java.util.List<String> restaurantIds = JsonPath.read(restaurantListJson, "$[*].id");
        int restaurantIndex = restaurantIds.indexOf(restaurantId);
        assertEquals(featuredImage, JsonPath.read(restaurantListJson, "$[" + restaurantIndex + "].featuredImageUrl"));
    }

    @Test void clientsCannotRequestPrivilegedRolesThroughRegistration() throws Exception {
        String email = "bad-role-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Bad Owner\",\"email\":\"" + email + "\",\"password\":\"password123\",\"accountType\":\"ADMIN\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.accountType").exists());
        assertEquals(false, users.findByEmail(email).isPresent());
    }
}
