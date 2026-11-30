package com.daelim.supportfit.api.error;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiErrorIntegrationTests {
    @Test
    void unknownPathReturnsDocumentedError(@LocalServerPort int port) throws Exception {
        var uri = URI.create("http://localhost:" + port + "/api/v1/missing");
        var request = HttpRequest.newBuilder(uri).header("Accept", "application/json").build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/json");
        var json = JsonPath.parse(response.body());
        assertThat(json.read("$.error.code", String.class)).isEqualTo("RESOURCE_NOT_FOUND");
        assertThat(json.read("$.error.message", String.class)).isNotBlank();
        List<?> details = json.read("$.error.details", List.class);
        assertThat(details).isEmpty();
        assertThat(UUID.fromString(json.read("$.error.traceId", String.class))).isNotNull();
    }
}
