package com.example.courier.delivery;

import com.example.courier.common.NotFoundException;
import com.example.courier.shipment.Shipment;
import com.example.courier.shipment.ShipmentRepository;
import com.example.courier.shipment.ShipmentStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class DeliveryHistoryService {

    private final DeliveryRepository deliveries;
    private final ShipmentRepository shipments;

    public DeliveryHistoryService(DeliveryRepository deliveries, ShipmentRepository shipments) {
        this.deliveries = deliveries;
        this.shipments = shipments;
    }

    public void record(Shipment shipment, ShipmentStatus status, String note, Instant at) {
        deliveries.save(new Delivery(shipment, status, note, at));
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> historyOf(Long shipmentId) {
        if (!shipments.existsById(shipmentId)) {
            throw new NotFoundException("Shipment", shipmentId);
        }
        return historyFor(shipmentId);
    }

    @Transactional(readOnly = true)
    public List<DeliveryResponse> historyFor(Long shipmentId) {
        return deliveries.findByShipmentIdOrderByOccurredAtAscIdAsc(shipmentId).stream()
                .map(DeliveryResponse::from)
                .toList();
    }

    public void deleteAllFor(Long shipmentId) {
        deliveries.deleteByShipmentId(shipmentId);
    }
}
