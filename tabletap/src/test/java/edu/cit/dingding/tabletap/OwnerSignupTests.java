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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.auth.owner-signup-code=test-owner-invite")
@AutoConfigureMockMvc
class OwnerSignupTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;

    @Test void validOwnerInviteCreatesOwnerAccountAndToken() throws Exception {
        String email = "owner-signup-" + UUID.randomUUID() + "@example.com";
        MvcResult result = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"New Owner\",\"email\":\"" + email + "\",\"phone\":\"1234567\",\"password\":\"password123\",\"accountType\":\"OWNER\",\"ownerSignupCode\":\"test-owner-invite\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.user.role").value("OWNER")).andReturn();
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        mvc.perform(get("/api/dashboard/owner").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
    }

    @Test void invalidOrMissingOwnerInviteCannotCreatePrivilegedAccount() throws Exception {
        String email = "bad-owner-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Bad Owner\",\"email\":\"" + email + "\",\"password\":\"password123\",\"accountType\":\"OWNER\",\"ownerSignupCode\":\"wrong\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message").value("A valid owner signup code is required"));
        assertEquals(false, users.findByEmail(email).isPresent());
    }

    @Test void clientsCannotRequestStaffRoleThroughRegistration() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Staff\",\"email\":\"staff-signup-" + UUID.randomUUID() + "@example.com\",\"password\":\"password123\",\"accountType\":\"STAFF\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.accountType").exists());
    }
}
