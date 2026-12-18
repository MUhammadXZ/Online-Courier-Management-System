package com.example.courier.delivery;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {

    List<Delivery> findByShipmentIdOrderByOccurredAtAscIdAsc(Long shipmentId);

    void deleteByShipmentId(Long shipmentId);
}
