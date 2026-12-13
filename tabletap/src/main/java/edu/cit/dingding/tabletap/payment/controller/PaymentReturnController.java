package edu.cit.dingding.tabletap.payment.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import edu.cit.dingding.tabletap.payment.model.PaymentStatus;
import edu.cit.dingding.tabletap.payment.service.PaymentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/payments")
public class PaymentReturnController {
    private final String frontendUrl;
    private final PaymentService payments;

    public PaymentReturnController(@Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
            PaymentService payments) {
        this.frontendUrl = frontendUrl;
        this.payments = payments;
    }

    @GetMapping("/return")
    public ResponseEntity<Void> paymentReturn(@RequestParam String status,
            @RequestParam(name = "reference_id", required = false) String referenceId,
            @RequestParam(name = "payment_session_id", required = false) String sessionId) {
        if (!status.equals("success") && !status.equals("failed")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid payment status");
        }

        PaymentStatus verifiedStatus = payments.checkPaymentStatusOnReturn(status, referenceId, sessionId);
        String redirectStatus = verifiedStatus == PaymentStatus.PAID ? "success"
                : verifiedStatus == PaymentStatus.FAILED ? "failed" : status;
        var redirectUri = UriComponentsBuilder.fromUriString(frontendUrl)
                .path("/payment/result")
                .queryParam("status", redirectStatus)
                .build()
                .toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(redirectUri).build();
    }
}
