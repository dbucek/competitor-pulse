package com.competitorpulse.apify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.competitorpulse.apify.Fetcher.Item;
import com.competitorpulse.apify.Fetcher.Result;
import com.competitorpulse.model.Platform;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Against a small stand-in for the Apify API, with items shaped like the examples in the actors' documentation. */
class FetcherTest {

    private static final Instant SINCE = Instant.parse("2026-12-01T00:00:00Z");
    private static final String FB = "https://www.facebook.com/cern";
    private static final String IG = "https://www.instagram.com/natgeo";

    private final Map<String, String> answers = new ConcurrentHashMap<>();
    private final Map<String, String> received = new ConcurrentHashMap<>();
    private HttpServer server;
    private String base;
    private Fetcher fetcher;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            received.put(path, new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            received.put("authorization", exchange.getRequestHeaders().getFirst("Authorization"));
            received.put(path + "?", String.valueOf(exchange.getRequestURI().getQuery()));
            String answer = answers.get(path);
            byte[] body = (answer == null ? "{\"error\":{\"message\":\"Monthly usage limit exceeded\"}}" : answer)
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(answer == null ? 402 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        base = "http://localhost:" + server.getAddress().getPort();
        fetcher = new Fetcher(new ApifyClient(base, "secret"), "1.00");
        answers.put("/v2/actor-runs/r1", "{\"data\":{\"id\":\"r1\",\"status\":\"SUCCEEDED\",\"defaultDatasetId\":\"d1\"}}");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void actorAnswers(String actor, String items) {
        answers.put("/v2/acts/" + actor + "/runs", "{\"data\":{\"id\":\"r1\",\"status\":\"RUNNING\"}}");
        answers.put("/v2/datasets/d1/items", items);
    }

    @Test
    void readsFacebookPosts() {
        actorAnswers(Fetcher.FACEBOOK, """
                [{"inputUrl":"https://www.facebook.com/cern","url":"https://www.facebook.com/cern/posts/pfbid1",
                  "postId":"77","time":"2026-12-20T13:00:05.000Z","timestamp":1768914005,"text":"Hello",
                  "media":[{"thumbnail":"https://img/1.jpg"}]},
                 {"inputUrl":"https://www.facebook.com/cern","url":"https://www.facebook.com/cern/posts/old",
                  "postId":"1","time":"2020-01-01T00:00:00.000Z","text":"Pinned long ago"}]""");

        Map<String, Result> results = fetcher.fetch(Platform.FACEBOOK, List.of(FB), SINCE, 10);

        assertThat(results.get(FB)).isEqualTo(new Result(List.of(new Item("77",
                "https://www.facebook.com/cern/posts/pfbid1", "Hello", Instant.parse("2026-12-20T13:00:05Z"),
                "https://img/1.jpg")), null));
        assertThat(received.get("authorization")).isEqualTo("Bearer secret");
        assertThat(received.get("/v2/acts/" + Fetcher.FACEBOOK + "/runs"))
                .contains("\"onlyPostsNewerThan\":\"2026-12-01T00:00:00Z\"");
        assertThat(received.get("/v2/acts/" + Fetcher.FACEBOOK + "/runs?")).contains("maxTotalChargeUsd=1.00");
    }

    @Test
    void readsInstagramPostsOfSeveralProfilesAndTheirErrors() {
        String other = "https://www.instagram.com/other";
        String gone = "https://www.instagram.com/gone";
        actorAnswers(Fetcher.INSTAGRAM, """
                [{"inputUrl":"https://www.instagram.com/natgeo","id":"5","url":"https://www.instagram.com/p/A/",
                  "caption":"Hi","timestamp":"2026-12-22T19:00:10.000Z","displayUrl":"https://img/2.jpg"},
                 {"inputUrl":"https://www.instagram.com/other","error":"no_items"},
                 {"inputUrl":"https://www.instagram.com/gone","error":"not_found","errorDescription":"No such page"}]""");

        Map<String, Result> results = fetcher.fetch(Platform.INSTAGRAM, List.of(IG, other, gone), SINCE, 10);

        assertThat(results.get(IG).items()).extracting(Item::text).containsExactly("Hi");
        assertThat(results.get(other)).isEqualTo(new Result(List.of(), null));
        assertThat(results.get(gone).error()).isEqualTo("No such page");
        assertThat(received.get("/v2/acts/" + Fetcher.INSTAGRAM + "/runs")).contains("\"basicData\"");
    }

    @Test
    void postsThatBelongToNoLinkAreReportedNotDropped() {
        actorAnswers(Fetcher.INSTAGRAM, "[{\"id\":\"5\",\"url\":\"https://www.instagram.com/p/A/\"}]");

        assertThat(fetcher.fetch(Platform.INSTAGRAM, List.of(IG), SINCE, 10).get(IG).error())
                .contains("could not be matched");
    }

    @Test
    void readsWebsiteLinks() {
        String page = "https://dev.cz/news";
        String missing = "https://down.cz/news";
        actorAnswers(Fetcher.WEBSITE, "[{\"url\":\"" + page + "\",\"htmlUrl\":\"" + base + "/v2/file\"}]");
        answers.put("/v2/file", """
                <a href="/news/tower"><img src="/t.jpg"></a><a href="/news/tower">New tower approved</a>
                <a href="/news?page=2">2</a><a href="https://elsewhere.cz/x">Someone else</a>
                <a href="/news#top">Back to the top</a>""");

        Map<String, Result> results = fetcher.fetch(Platform.WEBSITE, List.of(page, missing), SINCE, 10);

        assertThat(results.get(page).items()).containsExactly(new Item("dev.cz/news/tower",
                "https://dev.cz/news/tower", "New tower approved", null, "https://dev.cz/t.jpg"));
        assertThat(results.get(missing).error()).isEqualTo("The page could not be read");
    }

    @Test
    void passesOnWhyApifyRefused() {
        assertThatThrownBy(() -> fetcher.fetch(Platform.FACEBOOK, List.of(FB), SINCE, 10))
                .isInstanceOf(ApifyException.class).hasMessageContaining("Monthly usage limit exceeded");
    }

    @Test
    void aFailedRunIsAnError() {
        actorAnswers(Fetcher.FACEBOOK, "[]");
        answers.put("/v2/actor-runs/r1", "{\"data\":{\"id\":\"r1\",\"status\":\"TIMED-OUT\"}}");

        assertThatThrownBy(() -> fetcher.fetch(Platform.FACEBOOK, List.of(FB), SINCE, 10))
                .hasMessageContaining("TIMED-OUT");
    }
}
