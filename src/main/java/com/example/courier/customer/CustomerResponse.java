package com.example.courier.customer;

public record CustomerResponse(Long id, String name, String email, String phoneNumber) {

    static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getName(), customer.getEmail(), customer.getPhoneNumber());
    }
}
