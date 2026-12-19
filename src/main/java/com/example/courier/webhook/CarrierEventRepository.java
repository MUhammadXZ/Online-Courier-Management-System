package com.example.courier.webhook;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CarrierEventRepository extends JpaRepository<CarrierEvent, String> {
}
