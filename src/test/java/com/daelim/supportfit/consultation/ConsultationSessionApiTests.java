package com.daelim.supportfit.consultation;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "supportfit.privacy-version=test")
class ConsultationSessionApiTests {
    @LocalServerPort int port;

    private HttpResponse<String> post(String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/sessions"))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void createsSessionAndReturnsLocation() throws Exception {
        var response = post("""
                {"consent":{"privacyVersion":"test","accepted":true}}
                """);
        assertThat(response.statusCode()).isEqualTo(201);
        var json = JsonPath.parse(response.body());
        var id = UUID.fromString(json.read("$.sessionId", String.class));
        assertThat(response.headers().firstValue("Location")).contains("/api/v1/sessions/" + id);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(json.read("$.sessionToken", String.class)).matches("[A-Za-z0-9_-]{43}");
        assertThat(json.read("$.profileVersion", Integer.class)).isOne();
        assertThat(json.read("$.status", String.class)).isEqualTo("ACTIVE");
        assertThat(Instant.parse(json.read("$.expiresAt", String.class))).isAfter(Instant.now());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"consent":{"privacyVersion":"test","accepted":false}} |422|CONSENT_REQUIRED
            {"consent":{"privacyVersion":"old","accepted":true}}   |422|CONSENT_REQUIRED
            {}                                                    |422|VALIDATION_ERROR
            {"consent":{"privacyVersion":"test"}}                  |422|VALIDATION_ERROR
            {"consent":{"privacyVersion":"test","accepted":"true"}}|422|VALIDATION_ERROR
            {"consent":{"privacyVersion":"test","accepted":true,"extra":0}}|422|VALIDATION_ERROR
            {"consent":                                           |400|BAD_REQUEST
            """)
    void rejectsInvalidRequest(String body, int status, String code) throws Exception {
        var response = post(body);
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(JsonPath.parse(response.body()).read("$.error.code", String.class)).isEqualTo(code);
    }
}
