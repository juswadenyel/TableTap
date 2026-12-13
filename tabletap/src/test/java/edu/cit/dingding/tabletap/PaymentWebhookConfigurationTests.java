package edu.cit.dingding.tabletap;

import tools.jackson.databind.ObjectMapper;
import edu.cit.dingding.tabletap.payment.repository.PaymentRepository;
import edu.cit.dingding.tabletap.payment.service.PaymentService;
import edu.cit.dingding.tabletap.payment.service.XenditPaymentGateway;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class PaymentWebhookConfigurationTests {
    @Test
    void missingConfiguredCallbackTokenReturnsUnauthorizedBeforeProcessing() {
        PaymentRepository payments = mock(PaymentRepository.class);
        PaymentService service = new PaymentService(payments, mock(XenditPaymentGateway.class),
                new ObjectMapper(), mock(ApplicationEventPublisher.class),
                new BigDecimal("500.00"), "");

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> service.handleWebhook("not-json", "some-token"));

        assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatusCode());
        verifyNoInteractions(payments);
    }
}
