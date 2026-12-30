package com.competitorpulse.service;

import com.competitorpulse.model.Competitor;
import com.competitorpulse.model.Platform;
import com.competitorpulse.model.Post;
import com.competitorpulse.store.Store;
import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** The posts of all competitors. "Read" is shared: one person reading a post is enough. */
@Service
public class FeedService {

    private final Store store;
    private final Clock clock;

    public FeedService(Store store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /** Newest first; a null competitor or platform means any. */
    public List<Post> posts(boolean unreadOnly, Competitor competitor, Platform platform) {
        return store.locked(() -> store.posts().stream()
                .filter(post -> !unreadOnly || !post.isRead())
                .filter(post -> competitor == null || post.competitor() == competitor)
                .filter(post -> platform == null || post.platform() == platform)
                .sorted(Comparator.comparing(Post::time).reversed())
                .toList());
    }

    public Optional<Post> post(UUID id) {
        return store.locked(() -> store.posts().stream().filter(post -> post.id().equals(id)).findFirst());
    }

    public void setRead(Post post, boolean read, String reader) {
        store.locked(() -> {
            if (read) {
                post.markRead(reader, clock.instant());
            } else {
                post.markUnread();
            }
            store.save(post);
        });
    }
}
