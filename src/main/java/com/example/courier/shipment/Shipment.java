package com.example.courier.shipment;

import com.example.courier.customer.Customer;
import com.example.courier.office.Office;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "shipments", indexes = {
        @Index(name = "idx_shipment_status_created", columnList = "status, created_at"),
        @Index(name = "idx_shipment_customer", columnList = "customer_id")
})
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Public reference used for tracking; unique (and therefore indexed). */
    @Column(nullable = false, unique = true, length = 20)
    private String trackingNumber;

    @Column(nullable = false, length = 255)
    private String description;

    @Column(nullable = false, length = 255)
    private String destination;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // plain VARCHAR column, not a MySQL native ENUM
    @Column(nullable = false, length = 20)
    private ShipmentStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "origin_office_id")
    private Office originOffice;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Shipment() {
    }

    public Shipment(String trackingNumber, String description, String destination, Customer customer,
                    Office originOffice, Instant now) {
        this.trackingNumber = trackingNumber;
        this.description = description;
        this.destination = destination;
        this.customer = customer;
        this.originOffice = originOffice;
        this.status = ShipmentStatus.CREATED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public String getDescription() {
        return description;
    }

    public String getDestination() {
        return destination;
    }

    public ShipmentStatus getStatus() {
        return status;
    }

    public Customer getCustomer() {
        return customer;
    }

    public Office getOriginOffice() {
        return originOffice;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Moves the shipment to the next status or fails if the transition is not allowed. */
    public void changeStatus(ShipmentStatus next, Instant now) {
        if (!status.canTransitionTo(next)) {
            throw new IllegalStateException("Cannot change shipment status from " + status + " to " + next);
        }
        this.status = next;
        this.updatedAt = now;
    }
}
