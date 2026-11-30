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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "supportfit.privacy-version=test")
class ConsultationSessionApiTests {
    @LocalServerPort int port;

    @Autowired ConsultationSessionService sessions;
    @Autowired JdbcTemplate jdbc;

    private HttpResponse<String> get(UUID id, String token) throws Exception {
        return sessionRequest("GET", id, token);
    }

    private HttpResponse<String> sessionRequest(String method, UUID id, String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/sessions/" + id))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void deletingOwnSessionRemovesRowAndInvalidatesToken() throws Exception {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        var response = sessionRequest("DELETE", id, token);
        assertThat(response.statusCode()).isEqualTo(204);
        assertThat(response.body()).isEmpty();
        assertThat(jdbc.queryForObject("select count(*) from consultation_session where id = ?", Integer.class, id))
                .isZero();
        assertError(get(id, token), 401, "INVALID_SESSION");
        assertError(sessionRequest("DELETE", id, token), 401, "INVALID_SESSION");
    }

    @Test
    void onlyOwnerCanDeleteSession() throws Exception {
        var owner = sessions.create(true, "test");
        var other = sessions.create(true, "test");
        assertError(sessionRequest("DELETE", owner.sessionId(), null), 401, "INVALID_SESSION");
        assertError(sessionRequest("DELETE", owner.sessionId(), other.sessionToken()), 404, "RESOURCE_NOT_FOUND");
        assertThat(get(owner.sessionId(), owner.sessionToken()).statusCode()).isEqualTo(200);
        assertThat(get(other.sessionId(), other.sessionToken()).statusCode()).isEqualTo(200);
    }

    @Test
    void returnsOnlyPublicSessionFieldsToOwner() throws Exception {
        var session = sessions.create(true, "test");
        var response = get(session.sessionId(), session.sessionToken());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        var fields = JsonPath.parse(response.body()).<java.util.Map<String, Object>>read("$");
        assertThat(fields).containsOnlyKeys("sessionId", "status", "profileVersion", "createdAt", "expiresAt")
                .containsEntry("sessionId", session.sessionId().toString()).containsEntry("status", "ACTIVE")
                .containsEntry("profileVersion", 1);
        assertThat(Instant.parse((String) fields.get("expiresAt")))
                .isEqualTo(Instant.parse((String) fields.get("createdAt")).plusSeconds(86400));
    }

    @Test
    void rejectsMissingForgedExpiredAndDeletedTokens() throws Exception {
        var session = sessions.create(true, "test");
        assertError(get(session.sessionId(), null), 401, "INVALID_SESSION");
        assertError(get(session.sessionId(), "x".repeat(43)), 401, "INVALID_SESSION");
        jdbc.update("update consultation_session set created_at = CURRENT_TIMESTAMP - interval '2' day, "
                + "expires_at = CURRENT_TIMESTAMP - interval '1' day where id = ?", session.sessionId());
        assertError(get(session.sessionId(), session.sessionToken()), 401, "INVALID_SESSION");
        jdbc.update("delete from consultation_session where id = ?", session.sessionId());
        assertError(get(session.sessionId(), session.sessionToken()), 401, "INVALID_SESSION");
    }

    @Test
    void hidesOtherAndUnknownSessionsFromAuthenticatedCaller() throws Exception {
        var caller = sessions.create(true, "test");
        var other = sessions.create(true, "test");
        assertError(get(other.sessionId(), caller.sessionToken()), 404, "RESOURCE_NOT_FOUND");
        assertError(get(UUID.randomUUID(), caller.sessionToken()), 404, "RESOURCE_NOT_FOUND");
    }

    private void assertError(HttpResponse<String> response, int status, String code) {
        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(JsonPath.parse(response.body()).read("$.error.code", String.class)).isEqualTo(code);
    }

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
