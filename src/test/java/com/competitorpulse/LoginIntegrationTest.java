package com.competitorpulse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.competitorpulse.service.UserService;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginIntegrationTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        Path storage = Files.createTempDirectory("competitor-pulse-test");
        registry.add("pulse.storage.dir", storage::toString);
        registry.add("pulse.initial-admin.email", () -> "admin@example.com");
        registry.add("pulse.initial-admin.password", () -> "test-secret");
        // Never the real service, whatever the environment holds.
        registry.add("pulse.apify.token", () -> "");
        registry.add("pulse.monitor.cron", () -> "-");
    }

    @Autowired
    UserService users;

    @Value("${local.server.port}")
    int port;

    private final HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private boolean login(String email, String password) throws Exception {
        HttpResponse<Void> response = client.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=" + email + "&password=" + password)).build(),
                HttpResponse.BodyHandlers.discarding());
        return !response.headers().firstValue("Location").orElse("error").contains("error");
    }

    @Test
    void visitorsSeeOnlyTheLogin() throws Exception {
        assertThat(get("/").headers().firstValue("Location")).hasValueSatisfying(l -> assertThat(l).endsWith("/login"));
        assertThat(get("/post-images/" + UUID.randomUUID()).statusCode()).isEqualTo(302);
        assertThat(get("/login").statusCode()).isEqualTo(200);
        assertThat(get("/styles/pulse.css").statusCode()).isEqualTo(200);
    }

    @Test
    void anAdminLogsInByEmailInAnyCase() throws Exception {
        assertThat(login("Admin@Example.com", "test-secret")).isTrue();
        assertThat(get("/").statusCode()).isEqualTo(200);
        assertThat(get("/post-images/" + UUID.randomUUID()).statusCode()).isEqualTo(404);
    }

    @Test
    void fiveWrongPasswordsLockTheAccount() throws Exception {
        users.save(null, "Eva", "eva@example.com", "eva-secret");
        for (int i = 0; i < 5; i++) {
            assertThat(login("eva@example.com", "wrong")).isFalse();
        }
        assertThat(login("eva@example.com", "eva-secret")).isFalse();
    }

    @Test
    void refusesBadAccounts() {
        assertThatThrownBy(() -> users.save(null, "X", "ADMIN@example.com", "long-enough"))
                .hasMessageContaining("already");
        assertThatThrownBy(() -> users.save(null, "X", "x@example.com", "short")).hasMessageContaining("8");
        var admin = users.byEmail("admin@example.com").orElseThrow();
        assertThatThrownBy(() -> users.remove(admin, admin.id())).hasMessageContaining("your own");
    }
}
