package com.example.courier.payment;

import com.example.courier.common.NotFoundException;
import com.example.courier.shipment.Shipment;
import com.example.courier.shipment.ShipmentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class PaymentService {

    private final PaymentRepository payments;
    private final ShipmentRepository shipments;

    public PaymentService(PaymentRepository payments, ShipmentRepository shipments) {
        this.payments = payments;
        this.shipments = shipments;
    }

    public PaymentResponse create(PaymentRequest request) {
        Shipment shipment = shipments.findById(request.shipmentId())
                .orElseThrow(() -> new NotFoundException("Shipment", request.shipmentId()));
        return PaymentResponse.from(payments.save(new Payment(shipment, request.amount(), request.currencyOrDefault(), Instant.now())));
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(Long id) {
        return PaymentResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> listForShipment(Long shipmentId) {
        if (!shipments.existsById(shipmentId)) {
            throw new NotFoundException("Shipment", shipmentId);
        }
        return payments.findByShipmentIdOrderByIdAsc(shipmentId).stream().map(PaymentResponse::from).toList();
    }

    public PaymentResponse changeStatus(Long id, PaymentStatusRequest request) {
        Payment payment = find(id);
        payment.changeStatus(request.status());
        return PaymentResponse.from(payment);
    }

    private Payment find(Long id) {
        return payments.findById(id).orElseThrow(() -> new NotFoundException("Payment", id));
    }
}
