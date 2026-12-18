package com.example.courier.shipment;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ShipmentStatusRequest(@NotNull ShipmentStatus status, @Size(max = 255) String note) {
}
