package com.competitorpulse.model;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** One watched link of a competitor, with the outcome of its last check. */
public class Source {

    private final UUID id = UUID.randomUUID();
    private final Platform platform;
    private final String url;
    private Instant lastChecked;
    private Instant lastSuccess;
    /** What went wrong in the last check; null when it was fine. */
    private String error;
    /** Websites only: the links already seen on the page. */
    private Set<String> knownLinks = new HashSet<>();

    public Source(Platform platform, String url) {
        this.platform = platform;
        this.url = url;
    }

    public UUID id() {
        return id;
    }

    public Platform platform() {
        return platform;
    }

    public String url() {
        return url;
    }

    public Instant lastChecked() {
        return lastChecked;
    }

    public Instant lastSuccess() {
        return lastSuccess;
    }

    public String error() {
        return error;
    }

    public Set<String> knownLinks() {
        return knownLinks;
    }

    public void succeeded(Instant at) {
        lastChecked = at;
        lastSuccess = at;
        error = null;
    }

    public void failed(Instant at, String message) {
        lastChecked = at;
        error = message;
    }

    /** Always a new set: EclipseStore stores new objects by itself, but not changes inside a stored set. */
    public void addKnownLinks(Set<String> links) {
        Set<String> all = new HashSet<>(knownLinks);
        all.addAll(links);
        knownLinks = all;
    }
}
