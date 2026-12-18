package com.example.courier.payment;

public enum PaymentStatus {
    PENDING,
    PAID,
    REFUNDED;

    public boolean canTransitionTo(PaymentStatus next) {
        return switch (this) {
            case PENDING -> next == PAID;
            case PAID -> next == REFUNDED;
            case REFUNDED -> false;
        };
    }
}
