package com.example.courier.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Creates the first ADMIN from ADMIN_USERNAME / ADMIN_PASSWORD when no user with that name exists. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppUserRepository users;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;

    public AdminBootstrap(AppUserRepository users, PasswordEncoder encoder,
                          @Value("${app.admin.username:}") String username,
                          @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank() || password.isBlank()) {
            LOGGER.warn("ADMIN_USERNAME / ADMIN_PASSWORD not set: no admin user is created");
            return;
        }
        if (!users.existsByUsername(username)) {
            users.save(new AppUser(username, encoder.encode(password), Role.ADMIN, null, Instant.now()));
            LOGGER.info("Created initial admin user '{}'", username);
        }
    }
}
