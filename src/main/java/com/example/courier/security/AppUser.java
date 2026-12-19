package com.example.courier.security;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private Instant createdAt;

    /** Raised on password change or logout; tokens carrying an older version are rejected. */
    @Column(nullable = false)
    private int tokenVersion;

    /** Set only for CUSTOMER users. */
    @Column(name = "customer_id")
    private Long customerId;

    protected AppUser() {
    }

    public AppUser(String username, String passwordHash, Role role, Long customerId, Instant createdAt) {
        this.customerId = customerId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public int getTokenVersion() {
        return tokenVersion;
    }

    public Long getCustomerId() {
        return customerId;
    }

    /** Sets a new password and invalidates every token issued so far. */
    public void changePassword(String newHash) {
        this.passwordHash = newHash;
        this.tokenVersion++;
    }

    public void revokeTokens() {
        this.tokenVersion++;
    }
}
