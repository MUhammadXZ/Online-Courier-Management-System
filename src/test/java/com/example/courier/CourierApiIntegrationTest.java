package com.example.courier;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(roles = "ADMIN")
class CourierApiIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private long idOf(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long createCustomer() throws Exception {
        String email = "c-" + UUID.randomUUID() + "@example.com";
        return idOf(send(post("/api/customers"),
                "{\"name\":\"Alice\",\"email\":\"" + email + "\",\"phoneNumber\":\"+201000000000\"}")
                .andExpect(status().isCreated()));
    }

    private long createShipment(long customerId, Long officeId) throws Exception {
        String office = officeId == null ? "" : ",\"originOfficeId\":" + officeId;
        return idOf(send(post("/api/shipments"),
                "{\"description\":\"Books\",\"destination\":\"Berlin\",\"customerId\":" + customerId + office + "}")
                .andExpect(status().isCreated()));
    }

    private void changeStatus(long shipmentId, String status) throws Exception {
        send(patch("/api/shipments/" + shipmentId + "/status"), "{\"status\":\"" + status + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(status));
    }

    @Test
    void shipmentLifecycleIsTrackedFromCreationToDelivery() throws Exception {
        long customerId = createCustomer();
        long officeId = idOf(send(post("/api/offices"), "{\"name\":\"Cairo Hub\",\"location\":\"Nasr City\"}")
                .andExpect(status().isCreated()));

        ResultActions created = send(post("/api/shipments"),
                "{\"description\":\"Books\",\"destination\":\"Berlin\",\"customerId\":" + customerId
                        + ",\"originOfficeId\":" + officeId + "}")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.trackingNumber", matchesPattern("CMS-[A-Z0-9]{10}")))
                .andExpect(jsonPath("$.originOfficeId").value(officeId));
        long shipmentId = idOf(created);
        String tracking = JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.trackingNumber");

        changeStatus(shipmentId, "IN_TRANSIT");
        changeStatus(shipmentId, "OUT_FOR_DELIVERY");
        send(patch("/api/shipments/" + shipmentId + "/status"), "{\"status\":\"DELIVERED\",\"note\":\"Signed by Alice\"}")
                .andExpect(status().isOk());

        mvc.perform(get("/api/shipments/track/" + tracking))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.history", hasSize(4)))
                .andExpect(jsonPath("$.history[0].status").value("CREATED"))
                .andExpect(jsonPath("$.history[1].status").value("IN_TRANSIT"))
                .andExpect(jsonPath("$.history[2].status").value("OUT_FOR_DELIVERY"))
                .andExpect(jsonPath("$.history[3].status").value("DELIVERED"))
                .andExpect(jsonPath("$.history[3].note").value("Signed by Alice"));

        mvc.perform(get("/api/shipments/" + shipmentId + "/deliveries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)));
    }

    @Test
    void invalidStatusTransitionIsRejectedWithConflict() throws Exception {
        long shipmentId = createShipment(createCustomer(), null);

        send(patch("/api/shipments/" + shipmentId + "/status"), "{\"status\":\"DELIVERED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("CREATED to DELIVERED")));

        mvc.perform(get("/api/shipments/" + shipmentId))
                .andExpect(jsonPath("$.status").value("CREATED"));
    }

    @Test
    void unknownStatusValueIsRejected() throws Exception {
        long shipmentId = createShipment(createCustomer(), null);

        send(patch("/api/shipments/" + shipmentId + "/status"), "{\"status\":\"TELEPORTED\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void validationErrorsListTheOffendingFields() throws Exception {
        send(post("/api/customers"), "{\"name\":\"\",\"email\":\"not-an-email\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void missingRecordsReturnNotFound() throws Exception {
        mvc.perform(get("/api/shipments/999999")).andExpect(status().isNotFound());
        mvc.perform(get("/api/shipments/track/CMS-DOESNOTEXIST")).andExpect(status().isNotFound());
        mvc.perform(get("/api/customers/999999")).andExpect(status().isNotFound());
        send(post("/api/shipments"), "{\"description\":\"x\",\"destination\":\"y\",\"customerId\":999999}")
                .andExpect(status().isNotFound());
    }

    @Test
    void customerEmailMustBeUniqueAndUpdatesPersist() throws Exception {
        String email = "unique-" + UUID.randomUUID() + "@example.com";
        long id = idOf(send(post("/api/customers"), "{\"name\":\"Bob\",\"email\":\"" + email + "\"}")
                .andExpect(status().isCreated()));

        send(post("/api/customers"), "{\"name\":\"Other\",\"email\":\"" + email + "\"}")
                .andExpect(status().isConflict());

        send(put("/api/customers/" + id), "{\"name\":\"Bobby\",\"email\":\"" + email + "\",\"phoneNumber\":\"+49123\"}")
                .andExpect(status().isOk());

        mvc.perform(get("/api/customers/" + id))
                .andExpect(jsonPath("$.name").value("Bobby"))
                .andExpect(jsonPath("$.phoneNumber").value("+49123"));
    }

    @Test
    void managerBelongsToAnOffice() throws Exception {
        long officeId = idOf(send(post("/api/offices"), "{\"name\":\"Alex Hub\",\"location\":\"Smouha\"}")
                .andExpect(status().isCreated()));
        String email = "m-" + UUID.randomUUID() + "@example.com";

        send(post("/api/managers"), "{\"name\":\"Mona\",\"email\":\"" + email + "\",\"officeId\":" + officeId + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.officeName").value("Alex Hub"));

        send(post("/api/managers"), "{\"name\":\"Ghost\",\"email\":\"g-" + UUID.randomUUID() + "@example.com\",\"officeId\":999999}")
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/offices/" + officeId)).andExpect(status().isConflict());
    }

    @Test
    void paymentFollowsItsOwnLifecycle() throws Exception {
        long shipmentId = createShipment(createCustomer(), null);

        long paymentId = idOf(send(post("/api/payments"), "{\"shipmentId\":" + shipmentId + ",\"amount\":12.50}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.amount").value(12.5)));

        send(patch("/api/payments/" + paymentId + "/status"), "{\"status\":\"REFUNDED\"}")
                .andExpect(status().isConflict());
        send(patch("/api/payments/" + paymentId + "/status"), "{\"status\":\"PAID\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        mvc.perform(get("/api/payments").param("shipmentId", String.valueOf(shipmentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void paymentCurrencyDefaultsToEurAndIsValidated() throws Exception {
        long shipmentId = createShipment(createCustomer(), null);
        send(post("/api/payments"), "{\"shipmentId\":" + shipmentId + ",\"amount\":5}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency", equalTo("EUR")));
        send(post("/api/payments"), "{\"shipmentId\":" + shipmentId + ",\"amount\":5,\"currency\":\"usd\"}")
                .andExpect(status().isBadRequest());
        send(post("/api/payments"), "{\"shipmentId\":" + shipmentId + ",\"amount\":5,\"currency\":\"XXQ\"}")
                .andExpect(status().isBadRequest());
        send(post("/api/payments"), "{\"shipmentId\":" + shipmentId + ",\"amount\":5,\"currency\":\"EGP\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency", equalTo("EGP")));
    }

    @Test
    void paymentAmountMustBePositive() throws Exception {
        long shipmentId = createShipment(createCustomer(), null);

        send(post("/api/payments"), "{\"shipmentId\":" + shipmentId + ",\"amount\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
    }

    @Test
    void customerWithShipmentsCannotBeDeleted() throws Exception {
        long customerId = createCustomer();
        createShipment(customerId, null);

        mvc.perform(delete("/api/customers/" + customerId)).andExpect(status().isConflict());
        mvc.perform(get("/api/customers/" + customerId)).andExpect(status().isOk());
    }

    @Test
    void onlyUnshippedShipmentsCanBeDeleted() throws Exception {
        long customerId = createCustomer();
        long fresh = createShipment(customerId, null);
        long moving = createShipment(customerId, null);
        changeStatus(moving, "IN_TRANSIT");

        mvc.perform(delete("/api/shipments/" + moving)).andExpect(status().isConflict());
        mvc.perform(delete("/api/shipments/" + fresh)).andExpect(status().isNoContent());
        mvc.perform(get("/api/shipments/" + fresh)).andExpect(status().isNotFound());
    }

    @Test
    void shipmentsCanBeFilteredByStatusAndAreNewestFirst() throws Exception {
        long customerId = createCustomer();
        long first = createShipment(customerId, null);
        long second = createShipment(customerId, null);
        changeStatus(first, "CANCELLED");

        mvc.perform(get("/api/shipments").param("status", "CANCELLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", not(empty())))
                .andExpect(jsonPath("$.content[*].status", everyItem(equalTo("CANCELLED"))));

        mvc.perform(get("/api/shipments").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.content[0].id").value(second));
    }

    @Test
    void openApiDocumentationIsServed() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/shipments/track/{trackingNumber}")))
                .andExpect(content().string(containsString("Courier Management API")));
    }
}
