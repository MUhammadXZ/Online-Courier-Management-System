package com.example.courier.webhook;

import com.example.courier.shipment.ShipmentService;
import com.example.courier.shipment.ShipmentStatus;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;

/**
 * Lets a carrier report shipment status changes. The request is authenticated by an HMAC-SHA256 signature of
 * the raw body in {@code X-Signature: sha256=<hex>} (shared secret {@code CARRIER_WEBHOOK_SECRET}); the endpoint
 * is disabled when no secret is configured. Events are idempotent by {@code eventId} and go through the normal
 * status lifecycle, so an illegal transition is rejected with 409.
 */
@RestController
@RequestMapping("/api/webhooks")
public class CarrierWebhookController {

    public record CarrierEventRequest(
            @NotBlank @Size(max = 100) String eventId,
            @NotBlank String trackingNumber,
            @NotNull ShipmentStatus status,
            @Size(max = 255) String note) { }

    private final ShipmentService shipments;
    private final CarrierEventRepository events;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final String secret;

    public CarrierWebhookController(ShipmentService shipments, CarrierEventRepository events, ObjectMapper objectMapper,
                                    Validator validator, @Value("${app.webhook.secret:}") String secret) {
        this.shipments = shipments;
        this.events = events;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.secret = secret;
    }

    @PostMapping("/carrier")
    @Transactional
    public Map<String, String> receive(@RequestBody String rawBody,
                                       @RequestHeader(value = "X-Signature", required = false) String signature) {
        if (secret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Carrier webhook is not configured");
        }
        if (!validSignature(rawBody, signature)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid signature");
        }
        CarrierEventRequest event = parse(rawBody);
        if (events.existsById(event.eventId())) {
            return Map.of("result", "duplicate");
        }
        shipments.applyExternalStatus(event.trackingNumber(), event.status(), event.note());
        events.save(new CarrierEvent(event.eventId(), shipments.idOfTracking(event.trackingNumber()), Instant.now()));
        return Map.of("result", "applied");
    }

    private CarrierEventRequest parse(String rawBody) {
        try {
            CarrierEventRequest event = objectMapper.readValue(rawBody, CarrierEventRequest.class);
            var violations = validator.validate(event);
            if (!violations.isEmpty()) {
                String message = violations.stream().map(ConstraintViolation::getPropertyPath)
                        .map(Object::toString).sorted().reduce((a, b) -> a + ", " + b).orElse("");
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid event: " + message);
            }
            return event;
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed event body");
        }
    }

    private boolean validSignature(String body, String header) {
        if (header == null || !header.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(body.getBytes(StandardCharsets.UTF_8));
            byte[] given = HexFormat.of().parseHex(header.substring("sha256=".length()));
            return MessageDigest.isEqual(expected, given);
        } catch (IllegalArgumentException exception) {
            return false; // not valid hex
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
