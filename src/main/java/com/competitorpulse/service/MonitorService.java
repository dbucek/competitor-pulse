package com.competitorpulse.service;

import com.competitorpulse.apify.ApifyClient;
import com.competitorpulse.apify.ApifyException;
import com.competitorpulse.apify.Fetcher;
import com.competitorpulse.apify.Fetcher.Item;
import com.competitorpulse.apify.Fetcher.Result;
import com.competitorpulse.model.Competitor;
import com.competitorpulse.model.Platform;
import com.competitorpulse.model.Post;
import com.competitorpulse.model.Source;
import com.competitorpulse.store.Store;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Checks all links for new posts, on schedule or on request. */
@Service
public class MonitorService {

    /** The outcome of one check of all links. */
    public record Summary(int newPosts, int failedLinks) {
    }

    /** A new link starts with the posts of this period; a link that kept failing goes back this far at most. */
    static final Duration FIRST_PERIOD = Duration.ofDays(14);
    /** Read a little further back than the last check, for posts that showed up late. */
    static final Duration OVERLAP = Duration.ofHours(1);
    private static final int FIRST_LIMIT = 10;
    private static final int LIMIT = 30;
    /** More new links than this at once mean a rebuilt website, not news. */
    static final int MAX_NEW_LINKS = 20;

    private static final Logger log = LoggerFactory.getLogger(MonitorService.class);

    private final Store store;
    private final ApifyClient apify;
    private final Fetcher fetcher;
    private final ImageStore images;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();

    public MonitorService(Store store, ApifyClient apify, Fetcher fetcher, ImageStore images, Clock clock) {
        this.store = store;
        this.apify = apify;
        this.fetcher = fetcher;
        this.images = images;
        this.clock = clock;
    }

    @Scheduled(cron = "${pulse.monitor.cron}", zone = "${pulse.monitor.zone}")
    void checkOnSchedule() {
        if (apify.configured()) {
            check();
        } else {
            log.warn("Nothing checked: APIFY_TOKEN is not set");
        }
    }

    /** Checks in the background; empty when a check is already running. */
    public CompletableFuture<Optional<Summary>> checkNow() {
        return CompletableFuture.supplyAsync(this::check, Thread::startVirtualThread);
    }

    /** Empty when a check is already running. */
    Optional<Summary> check() {
        if (!running.compareAndSet(false, true)) {
            return Optional.empty();
        }
        try {
            int newPosts = 0;
            int failed = 0;
            for (Platform platform : Platform.values()) {
                // Links last read at the same time share a run. A failing one runs on its own, so it does not make
                // the others go further back and pay for old posts again.
                Map<Optional<Instant>, List<Source>> groups = store.locked(() -> store.competitors().stream()
                        .flatMap(competitor -> competitor.sources().stream())
                        .filter(source -> source.platform() == platform)
                        .collect(Collectors.groupingBy(source -> Optional.ofNullable(source.lastSuccess()),
                                LinkedHashMap::new, Collectors.toList())));
                for (var group : groups.entrySet()) {
                    Summary summary = check(platform, group.getKey().orElse(null), group.getValue());
                    newPosts += summary.newPosts();
                    failed += summary.failedLinks();
                }
            }
            log.info("Checked all links: {} new posts, {} failed links", newPosts, failed);
            return Optional.of(new Summary(newPosts, failed));
        } finally {
            running.set(false);
        }
    }

    private Summary check(Platform platform, Instant lastSuccess, List<Source> sources) {
        Instant now = clock.instant();
        Instant since = now.minus(FIRST_PERIOD);
        if (lastSuccess != null && lastSuccess.minus(OVERLAP).isAfter(since)) {
            since = lastSuccess.minus(OVERLAP);
        }
        List<String> urls = sources.stream().map(Source::url).distinct().toList();
        Map<String, Result> results = new HashMap<>();
        try {
            results.putAll(fetcher.fetch(platform, urls, since, lastSuccess == null ? FIRST_LIMIT : LIMIT));
        } catch (RuntimeException e) {
            log.warn("Checking {} failed", platform.label(), e);
            String message = e instanceof ApifyException ? e.getMessage() : "Unexpected error, see the log";
            urls.forEach(url -> results.put(url, new Result(List.of(), message)));
        }
        int newPosts = 0;
        int failed = 0;
        for (Source source : sources) {
            Result result = results.get(source.url());
            failed += result.error() == null ? 0 : 1;
            newPosts += save(source, result, now);
        }
        return new Summary(newPosts, failed);
    }

    /** Adds what is new to the feed and records the outcome on the source. */
    private int save(Source source, Result result, Instant now) {
        Map<Post, String> imageUrls = new LinkedHashMap<>();
        store.locked(() -> {
            // The link may have been removed while Apify was reading it.
            Optional<Competitor> competitor = store.competitors().stream()
                    .filter(c -> c.sources().contains(source)).findFirst();
            if (competitor.isEmpty()) {
                return;
            }
            boolean website = source.platform() == Platform.WEBSITE;
            Set<String> known = website ? source.knownLinks() : store.posts().stream()
                    .filter(post -> post.platform() == source.platform() && post.competitor() == competitor.get())
                    .map(Post::key).collect(Collectors.toCollection(HashSet::new));
            List<Item> fresh = new ArrayList<>(result.items().stream()
                    .filter(item -> !known.contains(item.key())).toList());
            if (website) {
                source.addKnownLinks(fresh.stream().map(Item::key).collect(Collectors.toSet()));
                if (source.lastSuccess() == null) {
                    // The first look only learns what is already there.
                    fresh.clear();
                } else if (fresh.size() > MAX_NEW_LINKS) {
                    String text = "The page changed a lot: " + fresh.size() + " new links";
                    fresh.clear();
                    fresh.add(new Item(source.url() + "@" + now, source.url(), text, now, null));
                }
            }
            for (Item item : fresh) {
                Post post = new Post(item.key(), competitor.get(), source.platform(), item.url(), item.text(),
                        item.time() == null ? now : item.time());
                store.posts().add(post);
                imageUrls.put(post, item.imageUrl());
            }
            if (!fresh.isEmpty()) {
                store.save(store.posts());
            }
            if (result.error() == null) {
                source.succeeded(now);
            } else {
                source.failed(now, result.error());
            }
            store.save(source);
        });
        // Outside the lock: downloads are slow.
        imageUrls.forEach((post, url) -> {
            String type = images.download(post.id(), url);
            if (type != null) {
                store.locked(() -> {
                    post.setImageType(type);
                    store.save(post);
                });
            }
        });
        return imageUrls.size();
    }
}
