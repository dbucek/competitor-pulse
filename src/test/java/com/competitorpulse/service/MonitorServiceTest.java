package com.competitorpulse.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MonitorServiceTest {

    private static final String FB = "https://www.facebook.com/dev";
    private static final String WEB = "https://dev.cz/news";
    private static final Instant START = Instant.parse("2026-12-30T10:00:00Z");

    @TempDir
    Path directory;

    private final Fetcher fetcher = mock();
    private final List<Instant> askedSince = new ArrayList<>();
    private Instant now = START;
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };
    private Store store;
    private MonitorService monitor;
    private FeedService feed;
    private CompetitorService competitors;

    @BeforeEach
    void open() {
        store = new Store(directory);
        monitor = new MonitorService(store, mock(ApifyClient.class), fetcher, mock(ImageStore.class), clock);
        feed = new FeedService(store, clock);
        competitors = new CompetitorService(store);
    }

    @AfterEach
    void close() {
        store.close();
    }

    private void reopen() {
        store.close();
        open();
    }

    private void answer(Platform platform, String url, Result result) {
        when(fetcher.fetch(eq(platform), any(), any(), anyInt())).thenAnswer(call -> {
            askedSince.add(call.getArgument(2));
            return Map.of(url, result);
        });
    }

    private static Result items(String... keys) {
        return new Result(java.util.Arrays.stream(keys)
                .map(key -> new Item(key, "https://dev.cz/" + key, "Text " + key, null, null)).toList(), null);
    }

    private List<Post> posts() {
        return feed.posts(false, null, null);
    }

    private Source source() {
        return competitors.all().getFirst().sources().getFirst();
    }

    @Test
    void addsEachPostOnceAlsoAfterARestart() {
        competitors.save(null, "Dev", List.of(FB));
        answer(Platform.FACEBOOK, FB, items("a"));
        assertThat(monitor.check().orElseThrow().newPosts()).isEqualTo(1);
        reopen();
        answer(Platform.FACEBOOK, FB, items("a", "b"));

        assertThat(monitor.check().orElseThrow().newPosts()).isEqualTo(1);

        reopen();
        assertThat(posts()).extracting(Post::key).containsExactlyInAnyOrder("a", "b");
        assertThat(posts().getFirst().competitor()).isSameAs(competitors.all().getFirst());
    }

    @Test
    void asksOnlyForPostsSinceTheLastSuccess() {
        competitors.save(null, "Dev", List.of(FB));
        answer(Platform.FACEBOOK, FB, items());
        monitor.check();
        now = START.plus(Duration.ofHours(2));
        answer(Platform.FACEBOOK, FB, new Result(List.of(), "Broken"));
        monitor.check();
        assertThat(source().error()).isEqualTo("Broken");
        now = START.plus(Duration.ofHours(4));
        answer(Platform.FACEBOOK, FB, items());
        monitor.check();

        assertThat(askedSince).containsExactly(START.minus(MonitorService.FIRST_PERIOD),
                START.minus(MonitorService.OVERLAP), START.minus(MonitorService.OVERLAP));
        assertThat(source().error()).isNull();
    }

    @Test
    void aFailedRunShowsOnTheLinkAndLeavesOtherPlatformsAlone() {
        competitors.save(null, "Dev", List.of(FB, WEB));
        when(fetcher.fetch(eq(Platform.FACEBOOK), any(), any(), anyInt())).thenThrow(new ApifyException("No credit"));
        answer(Platform.WEBSITE, WEB, items("x"));

        assertThat(monitor.check()).contains(new MonitorService.Summary(0, 1));

        reopen();
        assertThat(competitors.all().getFirst().sources()).extracting(Source::error).containsExactly("No credit", null);
    }

    @Test
    void aWebsiteStartsSilentThenReportsNewLinks() {
        competitors.save(null, "Dev", List.of(WEB));
        answer(Platform.WEBSITE, WEB, items("old1", "old2"));
        monitor.check();
        assertThat(posts()).isEmpty();
        reopen();
        now = START.plus(Duration.ofHours(2));
        answer(Platform.WEBSITE, WEB, items("new", "old1", "old2"));
        monitor.check();
        monitor.check();

        assertThat(posts()).extracting(Post::key).containsExactly("new");
        assertThat(posts().getFirst().time()).isEqualTo(now);
    }

    @Test
    void aRebuiltWebsiteIsOneFeedItem() {
        competitors.save(null, "Dev", List.of(WEB));
        answer(Platform.WEBSITE, WEB, items("old"));
        monitor.check();
        answer(Platform.WEBSITE, WEB, items(IntStream.range(0, MonitorService.MAX_NEW_LINKS + 1)
                .mapToObj(i -> "n" + i).toArray(String[]::new)));
        monitor.check();
        monitor.check();

        assertThat(posts()).singleElement().extracting(Post::text).asString().contains("21 new links");
    }

    @Test
    void readMarksAndRemovedCompetitorsSurviveARestart() {
        competitors.save(null, "Dev", List.of(FB));
        answer(Platform.FACEBOOK, FB, items("a", "b"));
        monitor.check();
        feed.setRead(posts().getFirst(), true, "Eva");
        competitors.remove(competitors.all().getFirst());
        reopen();

        assertThat(competitors.all()).isEmpty();
        assertThat(posts()).hasSize(2).allMatch(post -> post.competitor().name().equals("Dev"));
        assertThat(feed.posts(true, null, null)).hasSize(1);
        assertThat(posts().stream().filter(Post::isRead)).singleElement().extracting(Post::readBy).isEqualTo("Eva");
    }

    @Test
    void editingKeepsWhatWasReadFromUnchangedLinks() {
        competitors.save(null, "Dev", List.of(FB));
        answer(Platform.FACEBOOK, FB, items());
        monitor.check();
        Competitor dev = competitors.all().getFirst();
        competitors.save(dev, "Dev 2", List.of("facebook.com/dev/", WEB));
        reopen();

        assertThat(competitors.all()).extracting(Competitor::name).containsExactly("Dev 2");
        assertThat(competitors.all().getFirst().sources()).extracting(Source::lastSuccess).containsExactly(START, null);
    }
}
