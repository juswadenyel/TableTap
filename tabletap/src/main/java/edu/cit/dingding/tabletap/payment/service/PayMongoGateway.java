package edu.cit.dingding.tabletap.payment.service;

import java.math.BigDecimal;
import java.util.UUID;

public interface PayMongoGateway {
    CheckoutSession createCheckout(BigDecimal amount, UUID reference);
}
