package com.example.courier.shipment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    @EntityGraph(attributePaths = {"customer", "originOffice"})
    Optional<Shipment> findByTrackingNumber(String trackingNumber);

    @EntityGraph(attributePaths = {"customer", "originOffice"})
    Page<Shipment> findByStatus(ShipmentStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "originOffice"})
    Page<Shipment> findByCustomerId(Long customerId, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"customer", "originOffice"})
    Page<Shipment> findAll(Pageable pageable);
}
