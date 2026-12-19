package com.example.courier;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.hamcrest.Matchers.equalTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mvc;

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(body, "$.accessToken");
    }

    private String adminToken() throws Exception {
        return login("admin", "admin-password-for-tests");
    }

    @Test
    void apiRequiresAToken() throws Exception {
        mvc.perform(get("/api/customers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/customers").header("Authorization", "Bearer not.a.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void trackingByNumberAndApiDocsArePublic() throws Exception {
        mvc.perform(get("/api/shipments/track/CMS-UNKNOWN")).andExpect(status().isNotFound());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    @Test
    void wrongCredentialsAreRejected() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"password\":\"whatever\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminTokenOpensTheApi() throws Exception {
        mvc.perform(get("/api/customers").header("Authorization", adminToken())).andExpect(status().isOk());
    }

    @Test
    void staffCanReadButNotDeleteOrManageUsers() throws Exception {
        String name = "staff-" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/auth/users").header("Authorization", adminToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + name + "\",\"password\":\"long-enough-password\",\"role\":\"STAFF\"}"))
                .andExpect(status().isCreated());

        String staff = login(name, "long-enough-password");
        mvc.perform(get("/api/customers").header("Authorization", staff)).andExpect(status().isOk());
        mvc.perform(delete("/api/customers/1").header("Authorization", staff)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/users").header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"x-user\",\"password\":\"long-enough-password\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void weakPasswordsAndDuplicateUsernamesAreRejected() throws Exception {
        String admin = adminToken();
        mvc.perform(post("/api/auth/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"short-pw\",\"password\":\"short\",\"role\":\"STAFF\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"long-enough-password\",\"role\":\"STAFF\"}"))
                .andExpect(status().isConflict());
    }

    private long createUser(String admin, String name, String role, Long customerId) throws Exception {
        String extra = customerId == null ? "" : ",\"customerId\":" + customerId;
        String body = mvc.perform(post("/api/auth/users").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + name + "\",\"password\":\"long-enough-password\",\"role\":\"" + role + "\"" + extra + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void changingThePasswordRevokesEarlierTokens() throws Exception {
        String name = unique("pw");
        createUser(adminToken(), name, "STAFF", null);
        String old = login(name, "long-enough-password");

        mvc.perform(post("/api/auth/password").header("Authorization", old).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong\",\"newPassword\":\"another-long-password\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/password").header("Authorization", old).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"long-enough-password\",\"newPassword\":\"another-long-password\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/customers").header("Authorization", old)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + name + "\",\"password\":\"long-enough-password\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/customers").header("Authorization", login(name, "another-long-password")))
                .andExpect(status().isOk());
    }

    @Test
    void logoutRevokesAllTokensOfTheUser() throws Exception {
        String name = unique("out");
        createUser(adminToken(), name, "STAFF", null);
        String first = login(name, "long-enough-password");
        String second = login(name, "long-enough-password");

        mvc.perform(post("/api/auth/logout").header("Authorization", first)).andExpect(status().isNoContent());

        mvc.perform(get("/api/customers").header("Authorization", first)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/customers").header("Authorization", second)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/customers").header("Authorization", login(name, "long-enough-password")))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanResetAPasswordAndThatRevokesTheUsersTokens() throws Exception {
        String name = unique("reset");
        String admin = adminToken();
        long id = createUser(admin, name, "STAFF", null);
        String old = login(name, "long-enough-password");

        mvc.perform(post("/api/auth/users/" + id + "/password").header("Authorization", old)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"reset-by-the-admin\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/users/" + id + "/password").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\":\"reset-by-the-admin\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/customers").header("Authorization", old)).andExpect(status().isUnauthorized());
        login(name, "reset-by-the-admin");
    }

    private long createCustomerWithShipment(String admin) throws Exception {
        String created = mvc.perform(post("/api/customers").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"C\",\"email\":\"" + unique("c") + "@example.com\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long customerId = ((Number) JsonPath.read(created, "$.id")).longValue();
        mvc.perform(post("/api/shipments").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Box\",\"destination\":\"Berlin\",\"customerId\":" + customerId + "}"))
                .andExpect(status().isCreated());
        return customerId;
    }

    @Test
    void customerUserSeesOnlyTheirOwnShipments() throws Exception {
        String admin = adminToken();
        long mine = createCustomerWithShipment(admin);
        createCustomerWithShipment(admin); // somebody else's shipment
        String name = unique("cust");
        createUser(admin, name, "CUSTOMER", mine);
        String token = login(name, "long-enough-password");

        mvc.perform(get("/api/me/shipments").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.totalElements", equalTo(1)))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.content[0].customerId", equalTo((int) mine)));
        mvc.perform(get("/api/customers").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/shipments").header("Authorization", token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/me/shipments").header("Authorization", admin)).andExpect(status().isForbidden());
    }

    @Test
    void customerLinkIsValidatedWhenCreatingUsers() throws Exception {
        String admin = adminToken();
        mvc.perform(post("/api/auth/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nolink\",\"password\":\"long-enough-password\",\"role\":\"CUSTOMER\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/users").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"badlink\",\"password\":\"long-enough-password\",\"role\":\"STAFF\",\"customerId\":1}"))
                .andExpect(status().isBadRequest());
    }
}
