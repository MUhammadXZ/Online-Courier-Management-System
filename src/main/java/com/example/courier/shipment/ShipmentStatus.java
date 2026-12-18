package com.example.courier.shipment;

public enum ShipmentStatus {
    CREATED,
    IN_TRANSIT,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED;

    /** Allowed lifecycle: CREATED -> IN_TRANSIT -> OUT_FOR_DELIVERY -> DELIVERED, cancellable before delivery. */
    public boolean canTransitionTo(ShipmentStatus next) {
        return switch (this) {
            case CREATED -> next == IN_TRANSIT || next == CANCELLED;
            case IN_TRANSIT -> next == OUT_FOR_DELIVERY || next == CANCELLED;
            case OUT_FOR_DELIVERY -> next == DELIVERED || next == IN_TRANSIT;
            case DELIVERED, CANCELLED -> false;
        };
    }
}
