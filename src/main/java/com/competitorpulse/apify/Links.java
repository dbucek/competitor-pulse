package com.competitorpulse.apify;

import com.competitorpulse.model.Platform;
import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Understands the links people paste into the settings, and compares them with the ones Apify returns. */
public final class Links {

    private static final Pattern FACEBOOK_ID = Pattern.compile("(?:^|&)id=(\\d+)");

    private Links() {
    }

    public static Platform platform(String url) {
        String host = host(url);
        if (host.equals("facebook.com") || host.endsWith(".facebook.com") || host.equals("fb.com")) {
            return Platform.FACEBOOK;
        }
        return host.equals("instagram.com") || host.endsWith(".instagram.com") ? Platform.INSTAGRAM : Platform.WEBSITE;
    }

    /** The pasted link in the form to store; throws {@link IllegalArgumentException} when it cannot be watched. */
    public static String clean(String pasted) {
        String url = pasted.strip();
        if (!url.matches("(?i)https?://.*")) {
            url = "https://" + url;
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Not a valid link: " + pasted);
        }
        if (uri.getHost() == null || !uri.getHost().contains(".")) {
            throw new IllegalArgumentException("Not a valid link: " + pasted);
        }
        String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("/+$", "");
        switch (platform(url)) {
            case FACEBOOK -> {
                if (path.isEmpty() || path.startsWith("/groups")) {
                    throw new IllegalArgumentException("Not a Facebook page: " + pasted);
                }
                Matcher id = FACEBOOK_ID.matcher(uri.getRawQuery() == null ? "" : uri.getRawQuery());
                return "https://www.facebook.com" + path
                        + (path.equals("/profile.php") && id.find() ? "?id=" + id.group(1) : "");
            }
            case INSTAGRAM -> {
                if (!path.matches("/[A-Za-z0-9_.]+")) {
                    throw new IllegalArgumentException("Not an Instagram profile: " + pasted);
                }
                return "https://www.instagram.com" + path;
            }
            default -> {
                return url.replaceFirst("#.*$", "");
            }
        }
    }

    /** Two links with the same key lead to the same page. */
    public static String key(String url) {
        String key = url.strip().replaceFirst("(?i)^https?://(www\\.)?", "").replaceFirst("#.*$", "")
                .replaceFirst("/+$", "").replaceFirst("/\\?", "?");
        // Page and profile names ignore case; paths on websites may not.
        return platform(url) == Platform.WEBSITE ? key : key.toLowerCase(Locale.ROOT);
    }

    /** The lower-case host without "www."; empty when there is none. */
    public static String host(String url) {
        try {
            String host = URI.create(url.matches("(?i)https?://.*") ? url : "https://" + url).getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
