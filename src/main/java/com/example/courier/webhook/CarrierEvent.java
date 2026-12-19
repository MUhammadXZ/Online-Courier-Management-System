package com.example.courier.webhook;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/** Remembers processed carrier event ids so a redelivered webhook is applied only once. */
@Entity
@Table(name = "carrier_events")
public class CarrierEvent {

    @Id
    @Column(length = 100)
    private String eventId;

    @Column(nullable = false)
    private Long shipmentId;

    @Column(nullable = false)
    private Instant receivedAt;

    protected CarrierEvent() {
    }

    public CarrierEvent(String eventId, Long shipmentId, Instant receivedAt) {
        this.eventId = eventId;
        this.shipmentId = shipmentId;
        this.receivedAt = receivedAt;
    }

    public String getEventId() {
        return eventId;
    }
}
