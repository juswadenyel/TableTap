package edu.cit.dingding.tabletap.payment.service;

import java.math.BigDecimal;

public record XenditPaymentSession(String referenceId, String status, String currency, BigDecimal amount) {}
