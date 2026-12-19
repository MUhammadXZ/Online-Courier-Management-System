package com.example.courier;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CarrierWebhookIntegrationTest {

    private static final String SECRET = "test-webhook-secret";

    @Autowired
    private MockMvc mvc;

    private String adminToken() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin-password-for-tests\"}"))
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    private String newTrackingNumber() throws Exception {
        String admin = adminToken();
        String customer = mvc.perform(post("/api/customers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"W\",\"email\":\"w-" + UUID.randomUUID() + "@example.com\"}"))
                .andReturn().getResponse().getContentAsString();
        long customerId = ((Number) JsonPath.read(customer, "$.id")).longValue();
        String shipment = mvc.perform(post("/api/shipments").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Box\",\"destination\":\"Berlin\",\"customerId\":" + customerId + "}"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(shipment, "$.trackingNumber");
    }

    private static String sign(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return "sha256=" + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    private ResultActions send(String body, String signature) throws Exception {
        var request = post("/api/webhooks/carrier").contentType(MediaType.APPLICATION_JSON).content(body);
        if (signature != null) {
            request = request.header("X-Signature", signature);
        }
        return mvc.perform(request);
    }

    private static String event(String eventId, String tracking, String status) {
        return "{\"eventId\":\"" + eventId + "\",\"trackingNumber\":\"" + tracking + "\",\"status\":\"" + status + "\",\"note\":\"scan\"}";
    }

    @Test
    void signedEventIsAppliedOnceAndReplayIsIgnored() throws Exception {
        String tracking = newTrackingNumber();
        String body = event("evt-" + UUID.randomUUID(), tracking, "IN_TRANSIT");

        send(body, sign(body)).andExpect(status().isOk()).andExpect(jsonPath("$.result", equalTo("applied")));
        send(body, sign(body)).andExpect(status().isOk()).andExpect(jsonPath("$.result", equalTo("duplicate")));

        mvc.perform(get("/api/shipments/track/" + tracking))
                .andExpect(jsonPath("$.status", equalTo("IN_TRANSIT")))
                .andExpect(jsonPath("$.history", hasSize(2)));
    }

    @Test
    void missingOrWrongSignatureIsRejected() throws Exception {
        String tracking = newTrackingNumber();
        String body = event("evt-" + UUID.randomUUID(), tracking, "IN_TRANSIT");

        send(body, null).andExpect(status().isUnauthorized());
        send(body, "sha256=" + "0".repeat(64)).andExpect(status().isUnauthorized());
        send(body, "sha256=not-hex").andExpect(status().isUnauthorized());
        send(body + " ", sign(body)).andExpect(status().isUnauthorized()); // body changed after signing

        mvc.perform(get("/api/shipments/track/" + tracking)).andExpect(jsonPath("$.status", equalTo("CREATED")));
    }

    @Test
    void illegalTransitionsAndUnknownShipmentsAreRejected() throws Exception {
        String tracking = newTrackingNumber();
        String skip = event("evt-" + UUID.randomUUID(), tracking, "DELIVERED");
        send(skip, sign(skip)).andExpect(status().isConflict());

        String unknown = event("evt-" + UUID.randomUUID(), "CMS-UNKNOWN", "IN_TRANSIT");
        send(unknown, sign(unknown)).andExpect(status().isNotFound());

        String bad = "{\"eventId\":\"\",\"status\":\"IN_TRANSIT\"}";
        send(bad, sign(bad)).andExpect(status().isBadRequest());
    }
}
