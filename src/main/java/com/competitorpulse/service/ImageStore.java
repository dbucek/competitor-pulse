package com.competitorpulse.service;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Our own copies of post images: Facebook's and Instagram's image links expire after a few days, and Instagram does
 * not let other sites show them.
 */
@Component
public class ImageStore {

    private static final Logger log = LoggerFactory.getLogger(ImageStore.class);
    private static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    private static final int MAX_BYTES = 5_000_000;

    private final Path directory;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public ImageStore(@Value("${pulse.storage.dir}") Path storage) {
        directory = storage.resolve("images");
    }

    public Path file(UUID postId) {
        return directory.resolve(postId.toString());
    }

    /** Saves the image for the post and returns its content type; null when there is none to show. */
    public String download(UUID postId, String url) {
        if (url == null) {
            return null;
        }
        try {
            URI uri = URI.create(url);
            // The address comes from someone else's page: never let it reach into our own network.
            if (!"https".equals(uri.getScheme()) || !isPublic(uri.getHost())) {
                return null;
            }
            HttpResponse<InputStream> response = http.send(
                    HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20)).build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream body = response.body()) {
                String type = response.headers().firstValue("Content-Type").orElse("").replaceFirst(";.*", "").strip();
                if (response.statusCode() != 200 || !TYPES.contains(type)) {
                    return null;
                }
                byte[] bytes = body.readNBytes(MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) {
                    return null;
                }
                Files.createDirectories(directory);
                Files.write(file(postId), bytes);
                return type;
            }
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Could not save the image of post {}: {}", postId, e.toString());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    private static boolean isPublic(String host) throws IOException {
        for (InetAddress address : InetAddress.getAllByName(host)) {
            boolean uniqueLocal = address.getAddress().length == 16 && (address.getAddress()[0] & 0xfe) == 0xfc;
            if (address.isLoopbackAddress() || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                    || address.isAnyLocalAddress() || uniqueLocal) {
                return false;
            }
        }
        return true;
    }
}
