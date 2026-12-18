package com.example.courier.manager;

public record ManagerResponse(Long id, String name, String email, Long officeId, String officeName) {

    static ManagerResponse from(Manager manager) {
        return new ManagerResponse(manager.getId(), manager.getName(), manager.getEmail(),
                manager.getOffice().getId(), manager.getOffice().getName());
    }
}
