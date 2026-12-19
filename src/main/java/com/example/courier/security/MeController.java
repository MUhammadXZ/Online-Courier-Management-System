package com.example.courier.security;

import com.example.courier.common.PageResponse;
import com.example.courier.shipment.ShipmentResponse;
import com.example.courier.shipment.ShipmentService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoints for CUSTOMER users: they only ever see the shipments of the customer they are linked to. */
@RestController
@RequestMapping("/api/me")
public class MeController {

    private final AppUserRepository users;
    private final ShipmentService shipments;

    public MeController(AppUserRepository users, ShipmentService shipments) {
        this.users = users;
        this.shipments = shipments;
    }

    @GetMapping("/shipments")
    public PageResponse<ShipmentResponse> myShipments(Authentication authentication,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        Long customerId = users.findByUsername(authentication.getName()).orElseThrow().getCustomerId();
        return shipments.listForCustomer(customerId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    }
}
