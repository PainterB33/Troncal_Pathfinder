package com.troncalpathfinder.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class RouteApiIntegrationTest {
    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16");

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private MockMvc mockMvc;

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
        assertEquals("ASTAR", routeJson.path("algorithm").stringValue());
        assertEquals("OK", routeJson.path("status").stringValue());
        assertTrue(routeJson.path("stops").asInt() > 0);
        assertEquals(routeJson.path("path").size() - 1, routeJson.path("stops").asInt()
                + routeJson.path("transfers").asInt());

        HttpResult alreadyThere = post("/api/routes", """
                {"originId":2000,"destinationId":2000,"algorithm":"BFS"}
                """);
        assertEquals(200, alreadyThere.status());
        assertEquals("ALREADY_THERE", objectMapper.readTree(alreadyThere.body()).path("status").stringValue());

        HttpResult closedEndpoint = post("/api/routes", """
                {"originId":2000,"destinationId":7000,"algorithm":"DIJKSTRA","closedStationIds":[2000]}
                """);
        assertEquals("ENDPOINT_CLOSED", objectMapper.readTree(closedEndpoint.body()).path("status").stringValue());

        HttpResult compare = post("/api/routes/compare", """
                {"originId":2000,"destinationId":7000}
                """);
        JsonNode comparison = objectMapper.readTree(compare.body());
        assertEquals(200, compare.status());
        assertEquals(3, comparison.path("results").size());
        assertEquals(comparison.path("results").get(1).path("totalSeconds").asInt(),
                comparison.path("results").get(2).path("totalSeconds").asInt());
        assertTrue(comparison.path("note").stringValue().matches("BFS_DIFFERS|SAME_COST|NOT_APPLICABLE"));

        HttpResult missing = post("/api/routes", """
                {"originId":999999,"destinationId":7000,"algorithm":"BFS"}
                """);
        assertEquals(404, missing.status());
        assertEquals("STATION_NOT_FOUND", objectMapper.readTree(missing.body()).path("code").stringValue());

        HttpResult invalid = post("/api/routes", """
                {"originId":2000,"destinationId":7000,"algorithm":"BFS","transferPenaltySeconds":1801}
                """);
        assertEquals(400, invalid.status());
        assertEquals("INVALID_REQUEST", objectMapper.readTree(invalid.body()).path("code").stringValue());
        assertTrue(invalid.contentType().startsWith("application/problem+json"));
    }

    @Test
    void closedStationPassedThroughByRideIsMarkedNoStop() throws Exception {
        HttpResult openRoute = post("/api/routes", """
                {"originId":2000,"destinationId":7000,"algorithm":"ASTAR"}
                """);
        assertEquals(200, openRoute.status());
        JsonNode openPath = objectMapper.readTree(openRoute.body()).path("path");

        int passThroughIndex = -1;
        for (int i = 1; i < openPath.size() - 1; i++) {
            if ("RIDE".equals(openPath.get(i - 1).path("legToNext").stringValue())
                    && "RIDE".equals(openPath.get(i).path("legToNext").stringValue())) {
                passThroughIndex = i;
                break;
            }
        }
        assertTrue(passThroughIndex > 0, "expected an intermediate station surrounded by ride legs");
        int closedStationId = openPath.get(passThroughIndex).path("stationId").asInt();

        HttpResult closedRoute = post("/api/routes", """
                {"originId":2000,"destinationId":7000,"algorithm":"ASTAR","closedStationIds":[%d]}
                """.formatted(closedStationId));
        assertEquals(200, closedRoute.status());
        JsonNode closedBody = objectMapper.readTree(closedRoute.body());
        assertEquals("OK", closedBody.path("status").stringValue());
        assertEquals(objectMapper.readTree(openRoute.body()).path("totalSeconds").asInt(),
                closedBody.path("totalSeconds").asInt());

        JsonNode closedPath = closedBody.path("path");
        boolean foundPassThrough = false;
        for (JsonNode step : closedPath) {
            if (step.path("stationId").asInt() == closedStationId) {
                foundPassThrough = true;
                assertTrue(step.path("noStop").asBoolean());
            } else {
                assertEquals(false, step.path("noStop").asBoolean());
            }
        }
        assertTrue(foundPassThrough, "route should pass through the closed station");
    }

    @Test
    void registrationLoginLogoutAndMeUseBcryptAndHttpOnlySessionCookie() throws Exception {
        String email = "phase3-" + System.nanoTime() + "@example.com";
        String password = "secure-password-123";

        HttpResult anonymous = get("/api/auth/me", null);
        assertEquals(200, anonymous.status());
        assertEquals(false, objectMapper.readTree(anonymous.body()).path("authenticated").asBoolean());

        HttpResult registration = post("/api/auth/register", """
                {"email":"%s","password":"%s","lang":"en"}
                """.formatted(email, password));
        assertEquals(201, registration.status());
        String registerCookie = registration.setCookie();
        assertTrue(registerCookie.contains("HttpOnly"));
        assertTrue(registerCookie.contains("SameSite=Lax"));
        assertTrue(registerCookie.contains("Max-Age=604800"));
        assertTrue(!registerCookie.contains("; Secure"));
        String cookieValue = registerCookie.split(";", 2)[0];
        assertEquals(true, objectMapper.readTree(get("/api/auth/me", cookieValue).body())
                .path("authenticated").asBoolean());

        String passwordHash = jdbc.sql("SELECT password_hash FROM app_user WHERE lower(email) = :email")
                .param("email", email)
                .query(String.class).single();
        assertTrue(passwordHash.startsWith("$2"));
        assertTrue(!passwordHash.equals(password));

        HttpResult duplicate = post("/api/auth/register", """
                {"email":"%s","password":"%s"}
                """.formatted(email.toUpperCase(java.util.Locale.ROOT), password));
        assertEquals(409, duplicate.status());
        assertEquals("EMAIL_TAKEN", objectMapper.readTree(duplicate.body()).path("code").stringValue());

        HttpResult login = post("/api/auth/login", """
                {"email":"%s","password":"%s"}
                """.formatted(email.toUpperCase(java.util.Locale.ROOT), password));
        assertEquals(200, login.status());
        String loginCookie = login.setCookie().split(";", 2)[0];
        assertEquals(true, objectMapper.readTree(get("/api/auth/me", loginCookie).body())
                .path("authenticated").asBoolean());

        HttpResult badLogin = post("/api/auth/login", """
                {"email":"%s","password":"wrong-password"}
                """.formatted(email));
        assertEquals(401, badLogin.status());
        assertEquals("INVALID_CREDENTIALS", objectMapper.readTree(badLogin.body()).path("code").stringValue());

        HttpResult loggedOut = post("/api/auth/logout", "{}");
        assertEquals(200, loggedOut.status());
        assertTrue(loggedOut.setCookie().contains("Max-Age=0"));
        assertEquals(false, objectMapper.readTree(get("/api/auth/me", null).body())
                .path("authenticated").asBoolean());

        HttpResult protectedFavorites = get("/api/favorites", null);
        assertEquals(401, protectedFavorites.status());
        assertTrue(protectedFavorites.contentType().startsWith("application/problem+json"));
    }

    @Test
    void favoriteEndpointsRequireSessionAndEnforceOwnership() throws Exception {
        assertEquals(401, get("/api/favorites", null).status());
        assertEquals(401, post("/api/favorites", """
                {"originId":2000,"destinationId":7000,"algorithm":"ASTAR"}
                """).status());
        assertEquals(401, delete("/api/favorites/1", null).status());

        String suffix = Long.toString(System.nanoTime());
        String ownerCookie = registerAndGetCookie("owner-" + suffix + "@example.com");
        String otherCookie = registerAndGetCookie("other-" + suffix + "@example.com");

        HttpResult created = post("/api/favorites", """
                {"originId":2000,"destinationId":7000,"algorithm":"ASTAR"}
                """, ownerCookie);
        assertEquals(201, created.status());
        JsonNode favorite = objectMapper.readTree(created.body());
        long favoriteId = favorite.path("id").asLong();
        assertEquals(2000, favorite.path("origin").path("id").asInt());
        assertEquals(7000, favorite.path("destination").path("id").asInt());
        assertEquals("ASTAR", favorite.path("algorithm").stringValue());
        assertTrue(favorite.path("origin").path("name").stringValue().length() > 0);

        HttpResult duplicate = post("/api/favorites", """
                {"originId":2000,"destinationId":7000,"algorithm":"ASTAR"}
                """, ownerCookie);
        assertEquals(favoriteId, objectMapper.readTree(duplicate.body()).path("id").asLong());
        assertEquals(1, objectMapper.readTree(get("/api/favorites", ownerCookie).body()).size());
        assertEquals(0, objectMapper.readTree(get("/api/favorites", otherCookie).body()).size());

        HttpResult forbidden = delete("/api/favorites/" + favoriteId, otherCookie);
        assertEquals(403, forbidden.status());
        assertEquals("FAVORITE_FORBIDDEN", objectMapper.readTree(forbidden.body()).path("code").stringValue());

        HttpResult missing = delete("/api/favorites/999999", ownerCookie);
        assertEquals(404, missing.status());
        assertEquals("FAVORITE_NOT_FOUND", objectMapper.readTree(missing.body()).path("code").stringValue());

        assertEquals(204, delete("/api/favorites/" + favoriteId, ownerCookie).status());
        assertEquals(0, objectMapper.readTree(get("/api/favorites", ownerCookie).body()).size());
    }

    @Test
    void mockMvcVerifiesFavoriteSecurityBcryptAndHttpOnlyCookie() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/favorites"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/favorites")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originId\":2000,\"destinationId\":7000,\"algorithm\":\"ASTAR\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/favorites/1"))
                .andExpect(status().isUnauthorized());

        String suffix = Long.toString(System.nanoTime());
        String email = "mock-owner-" + suffix + "@example.com";
        String password = "mockmvc-password";
        var registration = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String setCookie = registration.getResponse().getHeader("Set-Cookie");
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("SameSite=Lax"));
        String token = setCookie.substring(0, setCookie.indexOf(';')).split("=", 2)[1];
        Cookie session = new Cookie("PATHFINDER_SESSION", token);

        String passwordHash = jdbc.sql("SELECT password_hash FROM app_user WHERE lower(email) = :email")
                .param("email", email).query(String.class).single();
        assertTrue(passwordHash.startsWith("$2"));
        assertTrue(!passwordHash.equals(password));

        String createdBody = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/api/favorites")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originId\":2000,\"destinationId\":7000,\"algorithm\":\"ASTAR\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long favoriteId = objectMapper.readTree(createdBody).path("id").asLong();

        var secondRegistration = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mock-other-" + suffix
                                + "@example.com\",\"password\":\"mockmvc-password\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String otherCookie = secondRegistration.getResponse().getHeader("Set-Cookie");
        String otherToken = otherCookie.substring(0, otherCookie.indexOf(';')).split("=", 2)[1];
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                        "/api/favorites/" + favoriteId)
                        .cookie(new Cookie("PATHFINDER_SESSION", otherToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void corsPreflightAllowsConfiguredOriginsWithCredentials() throws Exception {
        String origin = "https://troncal-pathfinder.onrender.com";
        var response = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .options("/api/favorites")
                        .header(HttpHeaders.ORIGIN, origin)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                .andReturn()
                .getResponse();

        assertEquals(200, response.getStatus());
        assertEquals(origin, response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        assertEquals("true", response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        assertTrue(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS).contains("POST"));
    }

    private String registerAndGetCookie(String email) throws Exception {
        HttpResult response = post("/api/auth/register", """
                {"email":"%s","password":"favorite-password"}
                """.formatted(email));
        assertEquals(201, response.status());
        return response.setCookie().split(";", 2)[0];
    }

    private HttpResult post(String path, String json) throws Exception {
        return post(path, json, null);
    }

    private HttpResult post(String path, String json, String cookie) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (cookie != null) builder.header("Cookie", cookie);
        HttpRequest request = builder.POST(HttpRequest.BodyPublishers.ofString(json)).build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request,
                HttpResponse.BodyHandlers.ofString());
        return new HttpResult(response.statusCode(), response.body(),
                response.headers().firstValue("Content-Type").orElse(""),
                response.headers().firstValue("Set-Cookie").orElse(""));
    }

    private HttpResult get(String path, String cookie) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
        if (cookie != null) builder.header("Cookie", cookie);
        HttpResponse<String> response = HttpClient.newHttpClient().send(builder.build(),
                HttpResponse.BodyHandlers.ofString());
        return new HttpResult(response.statusCode(), response.body(),
                response.headers().firstValue("Content-Type").orElse(""),
                response.headers().firstValue("Set-Cookie").orElse(""));
    }

    private HttpResult delete(String path, String cookie) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).DELETE();
        if (cookie != null) builder.header("Cookie", cookie);
        HttpResponse<String> response = HttpClient.newHttpClient().send(builder.build(),
                HttpResponse.BodyHandlers.ofString());
        return new HttpResult(response.statusCode(), response.body(),
                response.headers().firstValue("Content-Type").orElse(""),
                response.headers().firstValue("Set-Cookie").orElse(""));
    }

    private record HttpResult(int status, String body, String contentType, String setCookie) { }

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
