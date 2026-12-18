package com.example.courier.shipment;

import java.time.Instant;

public record ShipmentResponse(
        Long id,
        String trackingNumber,
        String description,
        String destination,
        ShipmentStatus status,
        Long customerId,
        Long originOfficeId,
        Instant createdAt,
        Instant updatedAt) {

    static ShipmentResponse from(Shipment shipment) {
        return new ShipmentResponse(
                shipment.getId(),
                shipment.getTrackingNumber(),
                shipment.getDescription(),
                shipment.getDestination(),
                shipment.getStatus(),
                shipment.getCustomer().getId(),
                shipment.getOriginOffice() == null ? null : shipment.getOriginOffice().getId(),
                shipment.getCreatedAt(),
                shipment.getUpdatedAt());
    }
}
