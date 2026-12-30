package com.rulesengine;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

/** Runs against a real PostgreSQL: see DB_URL in application.yml. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiIntegrationTest {
    @Autowired TestRestTemplate http;
    @Autowired JdbcTemplate jdbc;
    private final String name = "test-" + UUID.randomUUID();

    private Map<String, Object> rules(int limit) {
        return Map.of("defaultOutcome", "APPROVE", "rules", List.of(Map.of("id", "limit", "outcome", "DECLINE", "reason", "Over limit",
                "when", Map.of("field", "amount", "op", "GT", "value", limit))));
    }

    private int save(int limit) {
        return (int) http.postForObject("/api/rule-sets/{n}/versions", rules(limit), Map.class, name).get("version");
    }

    private void publish(int version) {
        assertThat(http.postForEntity("/api/rule-sets/{n}/versions/{v}/publish", null, Map.class, name, version).getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    private ResponseEntity<Map> decide(String id, Object amount) {
        return http.postForEntity("/api/decisions", Map.of("requestId", id, "ruleSet", name, "facts", Map.of("amount", amount)), Map.class);
    }

    private static String id() { return UUID.randomUUID().toString(); }

    @Test
    void draftHasNoEffectUntilPublishedAndRollbackWorks() {
        publish(save(100));
        int strict = save(10);
        assertThat(decide(id(), 50).getBody()).containsEntry("outcome", "APPROVE").containsEntry("version", 1);
        assertThat(http.postForObject("/api/rule-sets/{n}/versions/{v}/test", Map.of("amount", 50), Map.class, name, strict))
                .containsEntry("outcome", "DECLINE");
        publish(strict);
        assertThat(decide(id(), 50).getBody()).containsEntry("outcome", "DECLINE").containsEntry("version", 2);
        publish(1);
        assertThat(decide(id(), 50).getBody()).containsEntry("outcome", "APPROVE").containsEntry("version", 1);
    }

    @Test
    void retryReturnsTheFirstAnswerEvenAfterTheRulesChange() {
        publish(save(100));
        String id = id();
        decide(id, 50);
        publish(save(10));
        assertThat(decide(id, 50).getBody()).containsEntry("outcome", "APPROVE").containsEntry("version", 1);
        assertThat(decide(id, 51).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void simultaneousRetriesStoreOneDecision() throws Exception {
        publish(save(100));
        String id = id();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Callable<HttpStatus>> calls = java.util.Collections.nCopies(20, () -> (HttpStatus) decide(id, 50).getStatusCode());
            for (var call : pool.invokeAll(calls)) assertThat(call.get()).isEqualTo(HttpStatus.OK);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM decision WHERE request_id = ?", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void simultaneousSavesGetDifferentVersions() throws Exception {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var versions = new java.util.HashSet<Integer>();
            for (var call : pool.invokeAll(java.util.Collections.nCopies(10, (Callable<Integer>) () -> save(5)))) versions.add(call.get());
            assertThat(versions).hasSize(10);
        }
    }

    @Test
    void badInputGetsAClearError() {
        publish(save(100));
        assertThat(decide(id(), "lots").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.postForEntity("/api/rule-sets/{n}/versions", Map.of("rules", List.of()), Map.class, name).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(http.postForEntity("/api/rule-sets/{n}/versions/99/publish", null, Map.class, name).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
