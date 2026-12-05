package com.troncalpathfinder.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RouteApiIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private ObjectMapper objectMapper;

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("pathfinder.import.data-directory", RouteApiIntegrationTest::dataDirectory);
        registry.add("spring.flyway.locations", () -> "filesystem:" + Path.of(dataDirectory()).getParent()
                .resolve("backend/pathfinder-app/src/main/resources/db/migration"));
    }

    @Test
    void routeAndCompareEndpointsReturnResultsAndStableProblemCodes() throws Exception {
        HttpResult route = post("/api/routes", """
                {"originId":2000,"destinationId":7000,"algorithm":"ASTAR"}
                """);
        assertEquals(200, route.status());
        JsonNode routeJson = objectMapper.readTree(route.body());
        assertEquals("ASTAR", routeJson.path("algorithm").asText());
        assertEquals("OK", routeJson.path("status").asText());
        assertTrue(routeJson.path("stops").asInt() > 0);
        assertEquals(routeJson.path("path").size() - 1, routeJson.path("stops").asInt()
                + routeJson.path("transfers").asInt());

        HttpResult alreadyThere = post("/api/routes", """
                {"originId":2000,"destinationId":2000,"algorithm":"BFS"}
                """);
        assertEquals(200, alreadyThere.status());
        assertEquals("ALREADY_THERE", objectMapper.readTree(alreadyThere.body()).path("status").asText());

        HttpResult closedEndpoint = post("/api/routes", """
                {"originId":2000,"destinationId":7000,"algorithm":"DIJKSTRA","closedStationIds":[2000]}
                """);
        assertEquals("ENDPOINT_CLOSED", objectMapper.readTree(closedEndpoint.body()).path("status").asText());

        HttpResult compare = post("/api/routes/compare", """
                {"originId":2000,"destinationId":7000}
                """);
        JsonNode comparison = objectMapper.readTree(compare.body());
        assertEquals(200, compare.status());
        assertEquals(3, comparison.path("results").size());
        assertEquals(comparison.path("results").get(1).path("totalSeconds").asInt(),
                comparison.path("results").get(2).path("totalSeconds").asInt());
        assertTrue(comparison.path("note").asText().matches("BFS_DIFFERS|SAME_COST|NOT_APPLICABLE"));

        HttpResult missing = post("/api/routes", """
                {"originId":999999,"destinationId":7000,"algorithm":"BFS"}
                """);
        assertEquals(404, missing.status());
        assertEquals("STATION_NOT_FOUND", objectMapper.readTree(missing.body()).path("code").asText());

        HttpResult invalid = post("/api/routes", """
                {"originId":2000,"destinationId":7000,"algorithm":"BFS","transferPenaltySeconds":1801}
                """);
        assertEquals(400, invalid.status());
        assertEquals("INVALID_REQUEST", objectMapper.readTree(invalid.body()).path("code").asText());
        assertTrue(invalid.contentType().startsWith("application/problem+json"));
    }

    private HttpResult post(String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString());
        return new HttpResult(response.statusCode(), response.body(),
                response.headers().firstValue("Content-Type").orElse(""));
    }

    private record HttpResult(int status, String body, String contentType) { }

    private static String dataDirectory() {
        Path current = Path.of("").toAbsolutePath();
        while (current != null) {
            Path candidate = current.resolve("data");
            if (Files.isDirectory(candidate.resolve("raw"))) return candidate.toString();
            current = current.getParent();
        }
        throw new IllegalStateException("Could not locate repository data/raw directory");
    }
}
