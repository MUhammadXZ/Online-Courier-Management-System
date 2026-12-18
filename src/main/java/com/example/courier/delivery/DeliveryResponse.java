package com.example.courier.delivery;

import com.example.courier.shipment.ShipmentStatus;

import java.time.Instant;

public record DeliveryResponse(Long id, ShipmentStatus status, String note, Instant occurredAt) {

    static DeliveryResponse from(Delivery delivery) {
        return new DeliveryResponse(delivery.getId(), delivery.getStatus(), delivery.getNote(), delivery.getOccurredAt());
    }
}
