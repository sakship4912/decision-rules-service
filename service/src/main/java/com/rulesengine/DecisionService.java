package com.rulesengine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class DecisionService {
    private final RuleCache cache;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final MeterRegistry metrics;

    public DecisionService(RuleCache cache, JdbcTemplate jdbc, ObjectMapper json, MeterRegistry metrics) {
        this.cache = cache;
        this.jdbc = jdbc;
        this.json = json;
        this.metrics = metrics;
    }

    public static class NotFoundException extends RuntimeException {
        public NotFoundException(String message) { super(message); }
    }

    public static class RequestIdReusedException extends RuntimeException {
        public RequestIdReusedException() { super("requestId was already used with different data"); }
    }

    /** Decides once per requestId. A retry gets the stored answer, even if the rules have changed since. */
    public RuleSet.Result decide(String requestId, String name, Map<String, Object> facts) {
        RuleSet rules = cache.get(name).orElseThrow(() -> new NotFoundException("No published rules: " + name));
        RuleSet.Result result = metrics.timer("decision.evaluate", "rule_set", name)
                .record(() -> rules.evaluate(facts));
        String factsJson = write(facts);
        int inserted = jdbc.update("""
                INSERT INTO decision (request_id, rule_set, version, facts, outcome, rule_id, reason)
                VALUES (?, ?, ?, ?::jsonb, ?, ?, ?) ON CONFLICT (request_id) DO NOTHING""",
                requestId, name, result.version(), factsJson, result.outcome(), result.ruleId(), result.reason());
        if (inserted == 0) {
            return jdbc.query("""
                    SELECT outcome, rule_id, reason, version FROM decision
                    WHERE request_id = ? AND rule_set = ? AND facts = ?::jsonb""",
                    (rs, i) -> new RuleSet.Result(rs.getString(1), rs.getString(2), rs.getString(3), rs.getInt(4)),
                    requestId, name, factsJson).stream().findFirst().orElseThrow(RequestIdReusedException::new);
        }
        metrics.counter("decision.outcome", "rule_set", name, "outcome", result.outcome()).increment();
        return result;
    }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
