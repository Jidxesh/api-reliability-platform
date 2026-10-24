package dev.jidnesh.arp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import dev.jidnesh.arp.retention.ResultRetentionJob;
import dev.jidnesh.arp.support.IntegrationTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * End to end through real Postgres, Redis and Kafka: register, add an endpoint pointing at a
 * local stub, watch checks flow through the worker and processor, open and auto-resolve an
 * incident, and verify tenant isolation.
 */
class ApiFlowIT extends IntegrationTest {

    private static HttpServer stub;
    private static final AtomicInteger stubStatus = new AtomicInteger(200);
    private static final List<String> webhookBodies = new CopyOnWriteArrayList<>();

    @LocalServerPort
    int port;

    @Autowired
    ObjectMapper mapper;

    @BeforeAll
    static void startStub() throws Exception {
        stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/health", ex -> {
            ex.sendResponseHeaders(stubStatus.get(), -1);
            ex.close();
        });
        stub.createContext("/moved", ex -> {
            ex.getResponseHeaders().add("Location", "/health");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        stub.createContext("/webhook", ex -> {
            webhookBodies.add(new String(ex.getRequestBody().readAllBytes()));
            ex.sendResponseHeaders(204, -1);
            ex.close();
        });
        stub.start();
    }

    @AfterAll
    static void stopStub() {
        stub.stop(0);
    }

    @Test
    void monitorsEndpointOpensAndResolvesIncident() throws Exception {
        String token = register("alice-" + UUID.randomUUID() + "@example.com");
        RestClient api = client(token);
        api.put().uri("/api/settings").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("webhookUrl", stubBase() + "/webhook")).retrieve().toBodilessEntity();
        assertThat(status(api.post().uri("/api/settings/webhook/test"))).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(webhookBodies).anyMatch(b -> b.contains("TEST"));

        JsonNode created = json(api.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Stub", "url", stubUrl(), "httpMethod", "GET", "intervalSeconds", 30,
                        "timeoutMs", 2000, "expectedStatus", "200"))
                .retrieve().body(String.class));
        String id = created.get("id").asText();

        // First check succeeds.
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            JsonNode e = json(api.get().uri("/api/endpoints/{id}", id).retrieve().body(String.class));
            assertThat(e.get("status").asText()).isEqualTo("UP");
        });

        // Make the stub fail and force re-checks by shortening the schedule via the DB.
        stubStatus.set(503);
        forceDue(id, 3);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            JsonNode page = json(api.get().uri("/api/incidents?status=OPEN").retrieve().body(String.class));
            assertThat(page.get("totalItems").asInt()).isEqualTo(1);
            assertThat(page.get("items").get(0).get("failureReason").asText()).contains("503");
        });
        // The incident reached the user's webhook via Kafka and the alert consumer.
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(webhookBodies).anyMatch(b -> b.contains("\"OPENED\"") && b.contains("Stub")));

        // Recovery auto-resolves.
        stubStatus.set(200);
        forceDue(id, 1);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            JsonNode page = json(api.get().uri("/api/incidents?status=RESOLVED").retrieve().body(String.class));
            assertThat(page.get("totalItems").asInt()).isEqualTo(1);
            assertThat(page.get("items").get(0).get("resolution").asText()).isEqualTo("AUTO");
        });

        JsonNode metrics = json(api.get().uri("/api/endpoints/{id}/metrics?hours=1", id).retrieve().body(String.class));
        assertThat(metrics.get("summary").get("checks").asInt()).isGreaterThanOrEqualTo(4);
        assertThat(metrics.get("summary").get("failures").asInt()).isGreaterThanOrEqualTo(2);

        JsonNode summary = json(api.get().uri("/api/dashboard/summary").retrieve().body(String.class));
        assertThat(summary.get("totalEndpoints").asInt()).isEqualTo(1);
        assertThat(summary.get("openIncidents").asInt()).isZero();
    }

    @Test
    void followsRedirectsAndMatchesStatusRangesOnCheckNow() throws Exception {
        RestClient api = client(register("r-" + UUID.randomUUID() + "@example.com"));
        String moved = stubBase() + "/moved";

        JsonNode plain = json(api.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "No follow", "url", moved, "httpMethod", "GET", "intervalSeconds", 3600,
                        "timeoutMs", 2000, "expectedStatus", "2XX"))
                .retrieve().body(String.class));
        assertThat(plain.get("expectedStatus").asText()).isEqualTo("2xx");
        JsonNode follow = json(api.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Follow", "url", moved, "httpMethod", "GET", "intervalSeconds", 3600,
                        "timeoutMs", 2000, "expectedStatus", "200,204", "followRedirects", true))
                .retrieve().body(String.class));
        assertThat(follow.get("followRedirects").asBoolean()).isTrue();
        String plainId = plain.get("id").asText();
        String followId = follow.get("id").asText();

        // New endpoints are due immediately: without following, the 302 fails "2xx"; with it, 200 passes.
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            assertThat(endpoint(api, plainId).get("status").asText()).isEqualTo("DOWN");
            assertThat(endpoint(api, followId).get("status").asText()).isEqualTo("UP");
        });

        // "Check now" triggers another check long before the 1h interval.
        String before = endpoint(api, followId).get("lastCheckedAt").asText();
        assertThat(status(api.post().uri("/api/endpoints/{id}/check", followId))).isEqualTo(HttpStatus.ACCEPTED);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(endpoint(api, followId).get("lastCheckedAt").asText()).isNotEqualTo(before));

        assertThat(status(api.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Bad spec", "url", moved, "httpMethod", "GET", "intervalSeconds", 60,
                        "timeoutMs", 1000, "expectedStatus", "2x"))))
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Autowired
    ResultRetentionJob retention;

    @Test
    void retentionPurgesOnlyExpiredResults() throws Exception {
        RestClient api = client(register("p-" + UUID.randomUUID() + "@example.com"));
        String id = json(api.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Old", "url", stubUrl(), "httpMethod", "GET", "intervalSeconds", 3600,
                        "timeoutMs", 1000, "expectedStatus", "200", "active", false))
                .retrieve().body(String.class)).get("id").asText();
        jdbc.update("INSERT INTO monitoring_results (event_id, endpoint_id, checked_at, status) VALUES "
                + "(gen_random_uuid(), ?::uuid, now() - interval '40 days', 'UP'), "
                + "(gen_random_uuid(), ?::uuid, now() - interval '1 day', 'UP')", id, id);

        assertThat(retention.purge()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM monitoring_results WHERE endpoint_id = ?::uuid",
                Integer.class, id)).isEqualTo(1);
    }

    @Test
    void usersCannotSeeOrModifyEachOthersEndpoints() throws Exception {
        RestClient alice = client(register("a-" + UUID.randomUUID() + "@example.com"));
        RestClient bob = client(register("b-" + UUID.randomUUID() + "@example.com"));

        String id = json(alice.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Private", "url", stubUrl(), "httpMethod", "GET", "intervalSeconds", 60,
                        "timeoutMs", 1000, "expectedStatus", "200"))
                .retrieve().body(String.class)).get("id").asText();

        assertThat(status(bob.get().uri("/api/endpoints/{id}", id))).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status(bob.get().uri("/api/endpoints/{id}/metrics", id))).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(status(bob.delete().uri("/api/endpoints/{id}", id))).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(json(bob.get().uri("/api/endpoints").retrieve().body(String.class))).isEmpty();
        assertThat(status(alice.get().uri("/api/endpoints/{id}", id))).isEqualTo(HttpStatus.OK);
    }

    @Test
    void rejectsUnauthenticatedAndInvalidRequests() throws Exception {
        RestClient anon = RestClient.create("http://localhost:" + port);
        assertThat(status(anon.get().uri("/api/endpoints"))).isEqualTo(HttpStatus.UNAUTHORIZED);

        RestClient api = client(register("c-" + UUID.randomUUID() + "@example.com"));
        assertThat(status(api.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Bad", "url", "ftp://example.com", "httpMethod", "GET",
                        "intervalSeconds", 60, "timeoutMs", 1000, "expectedStatus", "200"))))
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(status(api.post().uri("/api/endpoints").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Too fast", "url", stubUrl(), "httpMethod", "GET",
                        "intervalSeconds", 1, "timeoutMs", 1000, "expectedStatus", "200"))))
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** Pulls the next check forward so the test doesn't wait a full interval. */
    private void forceDue(String id, int times) throws InterruptedException {
        for (int i = 0; i < times; i++) {
            jdbc.update("UPDATE monitored_endpoints SET next_check_at = now() WHERE id = ?::uuid", id);
            Thread.sleep(1200);
        }
    }

    private String register(String email) throws Exception {
        String body = RestClient.create("http://localhost:" + port).post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("name", "Test", "email", email, "password", "correct-horse-battery"))
                .retrieve().body(String.class);
        return json(body).get("token").asText();
    }

    private RestClient client(String token) {
        return RestClient.builder().baseUrl("http://localhost:" + port)
                .defaultHeader("Authorization", "Bearer " + token).build();
    }

    private static HttpStatusCode status(RestClient.RequestHeadersSpec<?> spec) {
        return spec.exchange((req, res) -> res.getStatusCode());
    }

    private JsonNode json(String body) throws Exception {
        return mapper.readTree(body);
    }

    private JsonNode endpoint(RestClient api, String id) throws Exception {
        return json(api.get().uri("/api/endpoints/{id}", id).retrieve().body(String.class));
    }

    private static String stubBase() {
        return "http://127.0.0.1:" + stub.getAddress().getPort();
    }

    private static String stubUrl() {
        return stubBase() + "/health";
    }
}
