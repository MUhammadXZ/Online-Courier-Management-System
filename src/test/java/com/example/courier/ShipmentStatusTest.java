package com.example.courier;

import com.example.courier.payment.PaymentStatus;
import com.example.courier.shipment.ShipmentStatus;
import org.junit.jupiter.api.Test;

import static com.example.courier.shipment.ShipmentStatus.CANCELLED;
import static com.example.courier.shipment.ShipmentStatus.CREATED;
import static com.example.courier.shipment.ShipmentStatus.DELIVERED;
import static com.example.courier.shipment.ShipmentStatus.IN_TRANSIT;
import static com.example.courier.shipment.ShipmentStatus.OUT_FOR_DELIVERY;
import static org.assertj.core.api.Assertions.assertThat;

class ShipmentStatusTest {

    @Test
    void happyPathIsAllowed() {
        assertThat(CREATED.canTransitionTo(IN_TRANSIT)).isTrue();
        assertThat(IN_TRANSIT.canTransitionTo(OUT_FOR_DELIVERY)).isTrue();
        assertThat(OUT_FOR_DELIVERY.canTransitionTo(DELIVERED)).isTrue();
    }

    @Test
    void failedDeliveryAttemptReturnsToTransit() {
        assertThat(OUT_FOR_DELIVERY.canTransitionTo(IN_TRANSIT)).isTrue();
    }

    @Test
    void cancellationIsOnlyPossibleBeforeOutForDelivery() {
        assertThat(CREATED.canTransitionTo(CANCELLED)).isTrue();
        assertThat(IN_TRANSIT.canTransitionTo(CANCELLED)).isTrue();
        assertThat(OUT_FOR_DELIVERY.canTransitionTo(CANCELLED)).isFalse();
    }

    @Test
    void finalStatesCannotChange() {
        for (ShipmentStatus next : ShipmentStatus.values()) {
            assertThat(DELIVERED.canTransitionTo(next)).isFalse();
            assertThat(CANCELLED.canTransitionTo(next)).isFalse();
        }
    }

    @Test
    void shipmentsCannotSkipSteps() {
        assertThat(CREATED.canTransitionTo(DELIVERED)).isFalse();
        assertThat(CREATED.canTransitionTo(OUT_FOR_DELIVERY)).isFalse();
        assertThat(IN_TRANSIT.canTransitionTo(DELIVERED)).isFalse();
    }

    @Test
    void paymentLifecycleIsPendingPaidRefunded() {
        assertThat(PaymentStatus.PENDING.canTransitionTo(PaymentStatus.PAID)).isTrue();
        assertThat(PaymentStatus.PAID.canTransitionTo(PaymentStatus.REFUNDED)).isTrue();
        assertThat(PaymentStatus.PENDING.canTransitionTo(PaymentStatus.REFUNDED)).isFalse();
        assertThat(PaymentStatus.REFUNDED.canTransitionTo(PaymentStatus.PAID)).isFalse();
    }
}
