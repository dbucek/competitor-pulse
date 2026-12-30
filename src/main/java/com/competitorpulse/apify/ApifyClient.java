package com.competitorpulse.apify;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs Apify actors over the REST API: start a run, wait for it to finish, read its dataset. */
@Component
public class ApifyClient {

    /** Usage of the Apify account in the current billing month, in USD. */
    public record Usage(double used, double limit) {
    }

    private static final Duration MAX_WAIT = Duration.ofMinutes(10);

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final String baseUrl;
    private final String token;

    public ApifyClient(@Value("${pulse.apify.base-url}") String baseUrl, @Value("${pulse.apify.token}") String token) {
        this.baseUrl = baseUrl;
        this.token = token.strip();
    }

    public boolean configured() {
        return !token.isEmpty();
    }

    /**
     * The dataset items of a new run of {@code actor} ({@code owner~name}).
     *
     * @param options run options as a query string, e.g. {@code memory=1024}
     */
    public JsonNode run(String actor, Map<String, Object> input, String options) {
        JsonNode run = parse(send(request("/v2/acts/" + actor + "/runs?timeout=" + MAX_WAIT.toSeconds() + "&" + options)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(input))))).path("data");
        String runId = run.path("id").asString("");
        Instant giveUp = Instant.now().plus(MAX_WAIT).plusSeconds(60);
        while (!finished(run)) {
            if (Instant.now().isAfter(giveUp)) {
                throw new ApifyException("The Apify run " + runId + " did not finish in time");
            }
            run = parse(send(request("/v2/actor-runs/" + runId + "?waitForFinish=60").GET())).path("data");
        }
        String status = run.path("status").asString("");
        if (!status.equals("SUCCEEDED")) {
            throw new ApifyException("The Apify run " + runId + " ended as " + status);
        }
        JsonNode items = parse(send(request("/v2/datasets/" + run.path("defaultDatasetId").asString("")
                + "/items?format=json").GET()));
        if (!items.isArray()) {
            throw new ApifyException("Unexpected answer from Apify");
        }
        return items;
    }

    /** A file saved by a run, by the URL found in its dataset. */
    public String file(String url) {
        if (!url.startsWith(baseUrl + "/")) {
            throw new ApifyException("Unexpected file address from Apify");
        }
        return send(request(url.substring(baseUrl.length())).GET());
    }

    public Usage usage() {
        JsonNode data = parse(send(request("/v2/users/me/limits").GET())).path("data");
        return new Usage(data.path("current").path("monthlyUsageUsd").asDouble(0),
                data.path("limits").path("maxMonthlyUsageUsd").asDouble(0));
    }

    private static boolean finished(JsonNode run) {
        return switch (run.path("status").asString("")) {
            case "READY", "RUNNING", "TIMING-OUT", "ABORTING" -> false;
            default -> true;
        };
    }

    private HttpRequest.Builder request(String path) {
        if (!configured()) {
            throw new ApifyException("APIFY_TOKEN is not set");
        }
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(90))
                .header("Authorization", "Bearer " + token);
    }

    private String send(HttpRequest.Builder request) {
        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ApifyException("Apify could not be reached: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApifyException("Interrupted while waiting for Apify");
        }
        return switch (response.statusCode()) {
            case 200, 201 -> response.body();
            case 401 -> throw new ApifyException("Apify refused the token");
            // Apify explains it, e.g. that the monthly usage limit was reached.
            default -> throw new ApifyException("Apify answered " + response.statusCode() + ": "
                    + errorMessage(response.body()));
        };
    }

    private String errorMessage(String body) {
        try {
            return json.readTree(body).path("error").path("message").asString("no details");
        } catch (JacksonException e) {
            return "no details";
        }
    }

    private JsonNode parse(String body) {
        try {
            return json.readTree(body);
        } catch (JacksonException e) {
            throw new ApifyException("Unexpected answer from Apify");
        }
    }
}
