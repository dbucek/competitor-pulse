package com.competitorpulse.apify;

import com.competitorpulse.model.Platform;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Reads the watched links with Apify's own actors. All links of a platform go into one run: the actors charge per
 * post and per start, so a run without new posts costs next to nothing.
 */
@Component
public class Fetcher {

    /** A post or, on a website, a link. {@code time} is null for websites; {@code imageUrl} may be null. */
    public record Item(String key, String url, String text, Instant time, String imageUrl) {
    }

    /** What was read from one link; {@code error} is null when it went well. */
    public record Result(List<Item> items, String error) {

        static Result failed(String error) {
            return new Result(List.of(), error);
        }
    }

    static final String FACEBOOK = "apify~facebook-posts-scraper";
    static final String INSTAGRAM = "apify~instagram-post-scraper";
    static final String WEBSITE = "apify~website-content-crawler";

    /** Shorter link texts are page numbers, arrows and the like. */
    private static final int MIN_LINK_TEXT = 5;

    private final ApifyClient apify;
    private final String maxCharge;

    public Fetcher(ApifyClient apify, @Value("${pulse.apify.max-charge-per-run}") String maxCharge) {
        this.apify = apify;
        this.maxCharge = maxCharge;
    }

    /**
     * The result for each of the {@code urls}.
     *
     * @param since only posts published after this; websites ignore it
     * @param limit the most posts to read per link
     */
    public Map<String, Result> fetch(Platform platform, List<String> urls, Instant since, int limit) {
        String after = since.truncatedTo(ChronoUnit.SECONDS).toString();
        return switch (platform) {
            case FACEBOOK -> posts(urls, since, apify.run(FACEBOOK, Map.of(
                    "startUrls", startUrls(urls),
                    "resultsLimit", limit,
                    "onlyPostsNewerThan", after), "maxTotalChargeUsd=" + maxCharge));
            case INSTAGRAM -> posts(urls, since, apify.run(INSTAGRAM, Map.of(
                    "username", urls,
                    "resultsLimit", limit,
                    "onlyPostsNewerThan", after,
                    // Detailed data costs extra and adds only comments and play counts.
                    "dataDetailLevel", "basicData"), "maxTotalChargeUsd=" + maxCharge));
            // Plain HTTP and little memory: this actor charges for memory and time.
            case WEBSITE -> websites(urls, apify.run(WEBSITE, Map.of(
                    "startUrls", startUrls(urls),
                    "crawlerType", "cheerio",
                    "maxCrawlDepth", 0,
                    "ignoreCanonicalUrl", true,
                    "htmlTransformer", "none",
                    "saveHtmlAsFile", true,
                    "saveMarkdown", false), "memory=1024"));
        };
    }

    private static List<Map<String, String>> startUrls(List<String> urls) {
        return urls.stream().map(url -> Map.of("url", url)).toList();
    }

    static Map<String, Result> posts(List<String> urls, Instant since, JsonNode items) {
        Map<String, List<Item>> found = new HashMap<>();
        Map<String, String> errors = new HashMap<>();
        boolean unmatched = false;
        for (JsonNode item : items) {
            String url = match(urls, item, "inputUrl", "facebookUrl", "url");
            if (url == null) {
                unmatched = true;
                continue;
            }
            String error = text(item, "error");
            if (error != null) {
                // Also reported for a page that simply has nothing new.
                if (!error.equals("no_items")) {
                    String description = text(item, "errorDescription");
                    errors.put(url, description == null ? error : description);
                }
                continue;
            }
            String link = text(item, "url");
            Instant time = time(item);
            // Pinned posts can come back whatever their age.
            if (link == null || time != null && time.isBefore(since)) {
                continue;
            }
            // Facebook writes the same post's link in different ways, so its id is the safer key.
            String id = first(text(item, "postId"), text(item, "id"), Links.key(link));
            String text = first(text(item, "text"), text(item, "caption"), "");
            found.computeIfAbsent(url, u -> new ArrayList<>())
                    .add(new Item(id, link, text, time, image(item)));
        }
        Map<String, Result> results = new LinkedHashMap<>();
        for (String url : urls) {
            String error = errors.get(url);
            if (error == null && unmatched && !found.containsKey(url)) {
                error = "Apify returned posts that could not be matched to a link";
            }
            results.put(url, new Result(found.getOrDefault(url, List.of()), error));
        }
        return results;
    }

    private Map<String, Result> websites(List<String> urls, JsonNode items) {
        Map<String, Result> results = new LinkedHashMap<>();
        urls.forEach(url -> results.put(url, Result.failed("The page could not be read")));
        for (JsonNode item : items) {
            String url = match(urls, item, "url");
            String file = text(item, "htmlUrl");
            if (url == null || file == null) {
                continue;
            }
            try {
                List<Item> links = links(apify.file(file), first(text(item.path("crawl"), "loadedUrl"), url));
                results.put(url, links.isEmpty()
                        ? Result.failed("No links on the page; it may need a browser to show its content")
                        : new Result(links, null));
            } catch (ApifyException e) {
                results.put(url, Result.failed(e.getMessage()));
            }
        }
        return results;
    }

    /** The links within the same website, each once, with its longest text (cards often link a picture and a title). */
    static List<Item> links(String html, String pageUrl) {
        Map<String, Item> links = new LinkedHashMap<>();
        for (Element a : Jsoup.parse(html, pageUrl).select("a[href]")) {
            String url = a.absUrl("href").replaceFirst("#.*$", "");
            String key = Links.key(url);
            if (!url.startsWith("http") || !Links.host(url).equals(Links.host(pageUrl))
                    || key.equals(Links.key(pageUrl))) {
                continue;
            }
            Element img = a.selectFirst("img[src]");
            String image = img == null || !img.absUrl("src").startsWith("http") ? null : img.absUrl("src");
            String text = a.text().strip();
            Item before = links.get(key);
            if (before != null) {
                text = before.text().length() >= text.length() ? before.text() : text;
                image = before.imageUrl() == null ? image : before.imageUrl();
            }
            links.put(key, new Item(key, url, text, null, image));
        }
        return links.values().stream().filter(link -> link.text().length() >= MIN_LINK_TEXT).toList();
    }

    private static String match(List<String> urls, JsonNode item, String... fields) {
        for (String field : fields) {
            String value = text(item, field);
            if (value != null) {
                for (String url : urls) {
                    if (Links.key(url).equals(Links.key(value))) {
                        return url;
                    }
                }
            }
        }
        return null;
    }

    private static Instant time(JsonNode item) {
        for (String field : List.of("time", "timestamp")) {
            try {
                String value = text(item, field);
                if (value != null) {
                    return Instant.parse(value);
                }
            } catch (DateTimeParseException e) {
                // Not a date in this field; try the next one.
            }
        }
        return null;
    }

    private static String image(JsonNode item) {
        JsonNode media = item.path("media").path(0);
        return first(text(item, "displayUrl"), text(media, "thumbnail"),
                text(media.path("photo_image"), "uri"));
    }

    private static String text(JsonNode node, String field) {
        String value = node.path(field).asString("");
        return value.isBlank() ? null : value;
    }

    private static String first(String... values) {
        for (String value : values) {
            if (value != null) {
                return value;
            }
        }
        return null;
    }
}
