package com.competitorpulse.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A competitor and the links watched for it. */
public class Competitor {

    private final UUID id = UUID.randomUUID();
    private String name;
    private List<Source> sources = new ArrayList<>();

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<Source> sources() {
        return List.copyOf(sources);
    }

    /** Always a new list: EclipseStore stores new objects by itself, but not changes inside a stored list. */
    public void setSources(List<Source> sources) {
        this.sources = new ArrayList<>(sources);
    }
}
