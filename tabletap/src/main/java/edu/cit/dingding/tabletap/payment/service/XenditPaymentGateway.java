package edu.cit.dingding.tabletap.payment.service;

import java.math.BigDecimal;
import java.util.UUID;

public interface XenditPaymentGateway {
    CheckoutSession createCheckout(BigDecimal amount, UUID reference);
    XenditPaymentSession fetchPaymentSession(String sessionId);
}
