package br.com.virarua.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class OrderAmounts {
    static final BigDecimal ZERO = new BigDecimal("0.00");

    private OrderAmounts() {}

    static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
