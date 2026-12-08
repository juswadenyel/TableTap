package edu.cit.dingding.tabletap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import edu.cit.dingding.tabletap.auth.service.EmailService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.when;
import org.springframework.web.util.UriComponentsBuilder;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndDashboardTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private EmailService emailService;

    private String register(String email) throws Exception {
        when(emailService.sendVerification(anyString(), anyString(), anyInt())).thenReturn(true);
        mvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("{\"fullName\":\"  Test Diner  \",\"email\":\"%s\",\"phone\":\"+65 1234567\",\"password\":\"password123\"}".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class); verify(emailService).sendVerification(eq(email), link.capture(), anyInt()); clearInvocations(emailService);
        String verificationToken = UriComponentsBuilder.fromUriString(link.getValue()).build().getQueryParams().getFirst("token");
        mvc.perform(get("/api/auth/verify-email").param("token", verificationToken)).andExpect(status().isOk());
        MvcResult result = mvc.perform(post("/api/auth/login").contentType("application/json").content("{\"email\":\"%s\",\"password\":\"password123\"}".formatted(email))).andExpect(status().isOk()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }

    @Test
    void registerSuccess() throws Exception {
        when(emailService.sendVerification(anyString(), anyString(), anyInt())).thenReturn(true);
        mvc.perform(post("/api/auth/register").contentType("application/json")
                        .content("{\"fullName\":\"New Diner\",\"email\":\"new-diner@example.com\",\"phone\":\"1234567\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("verification link")));
    }

    @Test
    void duplicateEmailReturnsConflict() throws Exception {
        String body = "{\"fullName\":\"Diner\",\"email\":\"duplicate@example.com\",\"password\":\"password123\"}";
        mvc.perform(post("/api/auth/register").contentType("application/json").content(body)).andExpect(status().isCreated());
        mvc.perform(post("/api/auth/register").contentType("application/json").content(body)).andExpect(status().isConflict());
    }

    @Test
    void badLoginReturnsUnauthorized() throws Exception {
        mvc.perform(post("/api/auth/login").contentType("application/json")
                        .content("{\"email\":\"missing@example.com\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void corsAllowsViteFallbackPort() throws Exception {
        mvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:5174")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5174"));
    }

    @Test
    void dinerCannotAccessOwnerDashboard() throws Exception {
        String token = register("dashboard-diner@example.com");
        mvc.perform(get("/api/dashboard/owner").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("Forbidden"));
    }
}
