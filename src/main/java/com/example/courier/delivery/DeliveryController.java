package com.example.courier.delivery;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/shipments/{shipmentId}/deliveries")
public class DeliveryController {

    private final DeliveryHistoryService history;

    public DeliveryController(DeliveryHistoryService history) {
        this.history = history;
    }

    @GetMapping
    public List<DeliveryResponse> history(@PathVariable Long shipmentId) {
        return history.historyOf(shipmentId);
    }
}
