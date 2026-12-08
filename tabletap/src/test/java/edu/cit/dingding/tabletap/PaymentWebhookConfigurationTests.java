package edu.cit.dingding.tabletap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"xendit.callback-token=", "app.resend.api-key="})
@AutoConfigureMockMvc
class PaymentWebhookConfigurationTests {
    @Autowired private MockMvc mvc;

    @Test
    void callbackIsRejectedWhenNoTokenIsConfigured() throws Exception {
        mvc.perform(post("/api/payments/webhook")
                        .header("x-callback-token", "unconfigured-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"event\":\"payment_session.completed\",\"data\":{}}"))
                .andExpect(status().isUnauthorized());
    }
}
