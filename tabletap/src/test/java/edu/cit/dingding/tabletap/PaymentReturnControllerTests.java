package edu.cit.dingding.tabletap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "app.frontend-url=http://localhost:5173",
        "app.resend.api-key="
})
@AutoConfigureMockMvc
class PaymentReturnControllerTests {
    @Autowired private MockMvc mvc;

    @Test
    void successStatusRedirectsWithoutAuthentication() throws Exception {
        UUID reservationId = UUID.randomUUID();
        mvc.perform(get("/api/payments/return")
                        .param("status", "success")
                        .param("reservationId", reservationId.toString()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("http://localhost:5173/reservations?payment=success&reservationId=" + reservationId));
    }

    @Test
    void otherAndMissingStatusesRedirectAsFailedWithoutAuthentication() throws Exception {
        mvc.perform(get("/api/payments/return").param("status", "cancelled"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("http://localhost:5173/reservations?payment=failed"));

        mvc.perform(get("/api/payments/return"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("http://localhost:5173/reservations?payment=failed"));
    }
}
