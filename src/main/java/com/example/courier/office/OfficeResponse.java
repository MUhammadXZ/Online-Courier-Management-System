package com.example.courier.office;

public record OfficeResponse(Long id, String name, String location) {

    static OfficeResponse from(Office office) {
        return new OfficeResponse(office.getId(), office.getName(), office.getLocation());
    }
}
