package com.example.courier.shipment;

import com.example.courier.delivery.DeliveryResponse;

import java.time.Instant;
import java.util.List;

public record TrackingResponse(
        String trackingNumber,
        ShipmentStatus status,
        String destination,
        Instant createdAt,
        List<DeliveryResponse> history) {
}
