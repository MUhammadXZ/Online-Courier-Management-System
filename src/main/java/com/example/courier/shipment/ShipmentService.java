package com.example.courier.shipment;

import com.example.courier.common.NotFoundException;
import com.example.courier.common.PageResponse;
import com.example.courier.customer.Customer;
import com.example.courier.customer.CustomerRepository;
import com.example.courier.delivery.DeliveryHistoryService;
import com.example.courier.office.Office;
import com.example.courier.office.OfficeRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@Transactional
public class ShipmentService {

    private final ShipmentRepository shipments;
    private final CustomerRepository customers;
    private final OfficeRepository offices;
    private final DeliveryHistoryService history;

    public ShipmentService(ShipmentRepository shipments, CustomerRepository customers,
                           OfficeRepository offices, DeliveryHistoryService history) {
        this.shipments = shipments;
        this.customers = customers;
        this.offices = offices;
        this.history = history;
    }

    public ShipmentResponse create(ShipmentRequest request) {
        Customer customer = customers.findById(request.customerId())
                .orElseThrow(() -> new NotFoundException("Customer", request.customerId()));
        Office office = request.originOfficeId() == null ? null : offices.findById(request.originOfficeId())
                .orElseThrow(() -> new NotFoundException("Office", request.originOfficeId()));

        Instant now = Instant.now();
        Shipment shipment = shipments.save(new Shipment(newTrackingNumber(), request.description(),
                request.destination(), customer, office, now));
        history.record(shipment, ShipmentStatus.CREATED, "Shipment registered", now);
        return ShipmentResponse.from(shipment);
    }

    @Transactional(readOnly = true)
    public ShipmentResponse get(Long id) {
        return ShipmentResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<ShipmentResponse> list(ShipmentStatus status, Pageable pageable) {
        var page = status == null ? shipments.findAll(pageable) : shipments.findByStatus(status, pageable);
        return PageResponse.of(page, ShipmentResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShipmentResponse> listForCustomer(Long customerId, Pageable pageable) {
        return PageResponse.of(shipments.findByCustomerId(customerId, pageable), ShipmentResponse::from);
    }

    /** Applies a status reported by an external system, through the same lifecycle rules and history. */
    public void applyExternalStatus(String trackingNumber, ShipmentStatus status, String note) {
        Shipment shipment = shipments.findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new NotFoundException("Shipment", trackingNumber));
        Instant now = Instant.now();
        shipment.changeStatus(status, now);
        history.record(shipment, status, note, now);
    }

    @Transactional(readOnly = true)
    public TrackingResponse track(String trackingNumber) {
        Shipment shipment = shipments.findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new NotFoundException("Shipment", trackingNumber));
        return new TrackingResponse(shipment.getTrackingNumber(), shipment.getStatus(), shipment.getDestination(),
                shipment.getCreatedAt(), history.historyFor(shipment.getId()));
    }

    public ShipmentResponse changeStatus(Long id, ShipmentStatusRequest request) {
        Shipment shipment = find(id);
        Instant now = Instant.now();
        shipment.changeStatus(request.status(), now);
        history.record(shipment, request.status(), request.note(), now);
        return ShipmentResponse.from(shipment);
    }

    /** Only shipments that have not left the origin (CREATED) or were cancelled can be deleted. */
    public void delete(Long id) {
        Shipment shipment = find(id);
        if (shipment.getStatus() != ShipmentStatus.CREATED && shipment.getStatus() != ShipmentStatus.CANCELLED) {
            throw new IllegalStateException("Only CREATED or CANCELLED shipments can be deleted");
        }
        history.deleteAllFor(id);
        shipments.delete(shipment);
        shipments.flush();
    }

    public Long idOfTracking(String trackingNumber) {
        return shipments.findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new NotFoundException("Shipment", trackingNumber)).getId();
    }

    private Shipment find(Long id) {
        return shipments.findById(id).orElseThrow(() -> new NotFoundException("Shipment", id));
    }

    private static String newTrackingNumber() {
        return "CMS-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }
}
