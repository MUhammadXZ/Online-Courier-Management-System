package com.example.courier.security;

public enum Role {
    /** Full access, including deletes and user management. */
    ADMIN,
    /** Can read and create/update records but not delete them. */
    STAFF
}
