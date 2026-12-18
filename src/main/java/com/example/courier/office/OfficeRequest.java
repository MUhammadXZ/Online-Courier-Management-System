package com.example.courier.office;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record OfficeRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 200) String location) {
}
