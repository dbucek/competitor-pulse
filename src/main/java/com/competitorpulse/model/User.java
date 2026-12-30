package com.competitorpulse.model;

import java.util.UUID;

/** An account. Everybody is an admin. */
public class User {

    private final UUID id = UUID.randomUUID();
    private String name;
    private String email;
    private String passwordHash;

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String email() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }
}
