package edu.cit.dingding.tabletap.payment.controller;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
public class PaymentReturnController {
    private final String frontendUrl;

    public PaymentReturnController(@Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    @GetMapping("/return")
    public ResponseEntity<Void> paymentReturn(@RequestParam(required = false) String status) {
        String paymentStatus = "success".equals(status) ? "success" : "failed";
        String baseUrl = frontendUrl.replaceAll("/+$", "");
        URI redirectUri = URI.create(baseUrl + "/reservations?payment=" + paymentStatus);
        return ResponseEntity.status(HttpStatus.FOUND).location(redirectUri).build();
    }
}
