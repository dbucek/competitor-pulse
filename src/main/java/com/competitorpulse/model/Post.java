package com.competitorpulse.model;

import java.time.Instant;
import java.util.UUID;

/** Something a competitor published. It keeps its competitor even after that one is removed from the settings. */
public class Post {

    private final UUID id = UUID.randomUUID();
    /** The platform's own id of the post, to recognise it when it is read again. */
    private final String key;
    private final Competitor competitor;
    private final Platform platform;
    private final String url;
    private final String text;
    /** When it was published; for websites, when it was found. */
    private final Instant time;
    /** The content type of the saved image; null without one. */
    private String imageType;
    /** Who ticked it as read, by name so it outlives the account; null while unread. */
    private String readBy;
    private Instant readAt;

    public Post(String key, Competitor competitor, Platform platform, String url, String text, Instant time) {
        this.key = key;
        this.competitor = competitor;
        this.platform = platform;
        this.url = url;
        this.text = text;
        this.time = time;
    }

    public UUID id() {
        return id;
    }

    public String key() {
        return key;
    }

    public Competitor competitor() {
        return competitor;
    }

    public Platform platform() {
        return platform;
    }

    public String url() {
        return url;
    }

    public String text() {
        return text;
    }

    public Instant time() {
        return time;
    }

    public String imageType() {
        return imageType;
    }

    public void setImageType(String imageType) {
        this.imageType = imageType;
    }

    public boolean isRead() {
        return readAt != null;
    }

    public String readBy() {
        return readBy;
    }

    public Instant readAt() {
        return readAt;
    }

    public void markRead(String by, Instant at) {
        readBy = by;
        readAt = at;
    }

    public void markUnread() {
        readBy = null;
        readAt = null;
    }
}
