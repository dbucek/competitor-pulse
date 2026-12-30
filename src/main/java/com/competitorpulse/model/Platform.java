package com.competitorpulse.model;

public enum Platform {
    FACEBOOK("Facebook"),
    INSTAGRAM("Instagram"),
    WEBSITE("Website");

    private final String label;

    Platform(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
