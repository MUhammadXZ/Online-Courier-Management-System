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
}
