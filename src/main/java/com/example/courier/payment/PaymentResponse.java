package com.example.courier.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(Long id, Long shipmentId, BigDecimal amount, String currency, PaymentStatus status, Instant createdAt) {

    static PaymentResponse from(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getShipment().getId(), payment.getAmount(), payment.getCurrency(),
                payment.getStatus(), payment.getCreatedAt());
    }
}
