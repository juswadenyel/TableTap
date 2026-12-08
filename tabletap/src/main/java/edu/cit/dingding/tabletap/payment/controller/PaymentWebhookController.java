package edu.cit.dingding.tabletap.payment.controller;

import edu.cit.dingding.tabletap.payment.service.PaymentService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController @RequestMapping("/api/payments")
public class PaymentWebhookController {
    private final PaymentService payments;
    public PaymentWebhookController(PaymentService payments) { this.payments = payments; }
    @PostMapping("/webhook") @ResponseStatus(HttpStatus.OK)
    public void webhook(@RequestBody String rawBody,
            @RequestHeader(name = "x-callback-token", required = false) String callbackToken) {
        payments.handleWebhook(rawBody, callbackToken);
    }
}
