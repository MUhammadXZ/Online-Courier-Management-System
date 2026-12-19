package com.example.courier.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import com.example.courier.common.NotFoundException;
import com.example.courier.customer.CustomerRepository;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public record LoginRequest(@NotBlank String username, @NotBlank String password) { }

    public record TokenResponse(String accessToken, String tokenType, long expiresIn) { }

    public record CreateUserRequest(
            @NotBlank @Size(min = 3, max = 50) String username,
            @NotBlank @Size(min = 12, max = 72) String password,
            @NotNull Role role,
            Long customerId) { }

    public record ChangePasswordRequest(@NotBlank String currentPassword,
            @NotBlank @Size(min = 12, max = 72) String newPassword) { }

    public record ResetPasswordRequest(@NotBlank @Size(min = 12, max = 72) String newPassword) { }

    public record UserResponse(Long id, String username, Role role) { }

    private final AppUserRepository users;
    private final CustomerRepository customers;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final Duration ttl;
    // Compared against when the username is unknown, so a wrong user and a wrong password take similar time.
    private final String dummyHash;

    public AuthController(AppUserRepository users, CustomerRepository customers, PasswordEncoder encoder, JwtEncoder jwtEncoder,
                          @Value("${app.jwt.ttl-minutes:60}") long ttlMinutes) {
        this.users = users;
        this.customers = customers;
        this.encoder = encoder;
        this.jwtEncoder = jwtEncoder;
        this.ttl = Duration.ofMinutes(ttlMinutes);
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        AppUser user = users.findByUsername(request.username()).orElse(null);
        boolean ok = encoder.matches(request.password(), user == null ? dummyHash : user.getPasswordHash());
        if (user == null || !ok) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("courier-api")
                .subject(user.getUsername())
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .claim("roles", List.of(user.getRole().name()))
                .claim("ver", user.getTokenVersion())
                .build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new TokenResponse(token, "Bearer", ttl.toSeconds());
    }

    @PostMapping("/users")
    @Transactional
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        if (users.existsByUsername(request.username())) {
            throw new IllegalStateException("Username already exists");
        }
        if (request.role() == Role.CUSTOMER) {
            if (request.customerId() == null || !customers.existsById(request.customerId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A CUSTOMER user needs the id of an existing customer");
            }
        } else if (request.customerId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "customerId is only allowed for CUSTOMER users");
        }
        AppUser saved = users.save(new AppUser(request.username(), encoder.encode(request.password()),
                request.role(), request.customerId(), Instant.now()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new UserResponse(saved.getId(), saved.getUsername(), saved.getRole()));
    }

    /** Changes the caller's own password; every token issued before (including this one) stops working. */
    @PostMapping("/password")
    @Transactional
    public ResponseEntity<Void> changePassword(Authentication authentication,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        AppUser user = users.findByUsername(authentication.getName()).orElseThrow();
        if (!encoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Current password is wrong");
        }
        user.changePassword(encoder.encode(request.newPassword()));
        return ResponseEntity.noContent().build();
    }

    /** Signs the caller out everywhere by revoking all of their tokens. */
    @PostMapping("/logout")
    @Transactional
    public ResponseEntity<Void> logout(Authentication authentication) {
        users.findByUsername(authentication.getName()).orElseThrow().revokeTokens();
        return ResponseEntity.noContent().build();
    }

    /** Admin reset of another user's password; revokes that user's tokens. */
    @PostMapping("/users/{id}/password")
    @Transactional
    public ResponseEntity<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordRequest request) {
        AppUser user = users.findById(id).orElseThrow(() -> new NotFoundException("User", id));
        user.changePassword(encoder.encode(request.newPassword()));
        return ResponseEntity.noContent().build();
    }
}
