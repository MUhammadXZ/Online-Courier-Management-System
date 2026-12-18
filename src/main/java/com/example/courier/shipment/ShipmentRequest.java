package com.example.courier.shipment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ShipmentRequest(
        @NotBlank @Size(max = 255) String description,
        @NotBlank @Size(max = 255) String destination,
        @NotNull Long customerId,
        Long originOfficeId) {
}
