package edu.cit.dingding.tabletap.payment.controller;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

@RestController
@RequestMapping("/api/payments")
public class PaymentReturnController {
    private final String frontendUrl;

    public PaymentReturnController(@Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    @GetMapping("/return")
    public ResponseEntity<Void> paymentReturn(@RequestParam(required = false) String status,
            @RequestParam(required = false) String reservationId) {
        String paymentStatus = "success".equals(status) ? "success" : "failed";
        String baseUrl = frontendUrl.replaceAll("/+$", "");
        UriComponentsBuilder redirect = UriComponentsBuilder.fromUriString(baseUrl + "/reservations")
                .queryParam("payment", paymentStatus);
        if ("success".equals(paymentStatus) && reservationId != null) {
            redirect.queryParam("reservationId", reservationId);
        }
        URI redirectUri = redirect.build().encode().toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(redirectUri).build();
    }
}
