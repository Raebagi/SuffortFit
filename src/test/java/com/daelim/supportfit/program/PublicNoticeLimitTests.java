package com.daelim.supportfit.program;

import com.daelim.supportfit.api.error.RateLimitExceeded;
import java.time.Duration;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import com.jayway.jsonpath.JsonPath;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "supportfit.notices.max-reads-per-minute=1")
class PublicNoticeLimitTests {
    @Test
    void listAndDetailShareThePublicReadLimit(@LocalServerPort int port) throws Exception {
        var client = HttpClient.newHttpClient();
        var list = URI.create("http://localhost:" + port + "/api/v1/official-notices");
        var detail = URI.create(list + "/versions/" + UUID.randomUUID());
        var first = client.send(HttpRequest.newBuilder(list).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(first.statusCode()).isEqualTo(200);
        var limited = client.send(HttpRequest.newBuilder(detail).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.headers().firstValueAsLong("Retry-After").orElseThrow()).isBetween(1L, 60L);
        assertThat(JsonPath.parse(limited.body()).read("$.error.code", String.class)).isEqualTo("RATE_LIMITED");
    }

    @Test void newWindowAllowsReadsAgain() {
        var limit = new PublicNoticeLimit(2);
        long now = System.nanoTime() + Duration.ofMinutes(1).toNanos();
        limit.reserve(now);
        limit.reserve(now);
        assertThatThrownBy(() -> limit.reserve(now+1)).isInstanceOfSatisfying(RateLimitExceeded.class,
                error -> assertThat(error.retryAfter()).isEqualTo(60));
        limit.reserve(now + Duration.ofMinutes(1).toNanos());
    }
}
