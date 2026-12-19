package com.example.courier.delivery;

import com.example.courier.shipment.Shipment;
import com.example.courier.shipment.ShipmentStatus;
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

/** One entry in a shipment's tracking history, written every time the shipment changes status. */
@Entity
@Table(name = "deliveries", indexes = @Index(name = "idx_delivery_shipment_time", columnList = "shipment_id, occurred_at"))
public class Delivery {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false)
    private Shipment shipment;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // plain VARCHAR column, not a MySQL native ENUM
    @Column(nullable = false, length = 20)
    private ShipmentStatus status;

    @Column(length = 255)
    private String note;

    @Column(nullable = false)
    private Instant occurredAt;

    protected Delivery() {
    }

    public Delivery(Shipment shipment, ShipmentStatus status, String note, Instant occurredAt) {
        this.shipment = shipment;
        this.status = status;
        this.note = note;
        this.occurredAt = occurredAt;
    }

    public Long getId() {
        return id;
    }

    public ShipmentStatus getStatus() {
        return status;
    }

    public String getNote() {
        return note;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
