package com.rulesengine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository
public class RuleRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public RuleRepository(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public record Version(int version, boolean active, JsonNode definition) {}

    /** The advisory lock makes two people who save at the same moment get two different numbers. */
    @Transactional
    public int save(String ruleSet, JsonNode definition) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtext(?))", rs -> {}, ruleSet);
        return jdbc.queryForObject("""
                INSERT INTO rule_version (rule_set, version, definition)
                SELECT ?, COALESCE(MAX(version), 0) + 1, ?::jsonb FROM rule_version WHERE rule_set = ?
                RETURNING version""", Integer.class, ruleSet, definition.toString(), ruleSet);
    }

    public void activate(String ruleSet, int version) {
        jdbc.update("""
                INSERT INTO active_version (rule_set, version) VALUES (?, ?)
                ON CONFLICT (rule_set) DO UPDATE SET version = EXCLUDED.version, published_at = now()""",
                ruleSet, version);
    }

    public Map<String, Integer> activeVersions() {
        return jdbc.query("SELECT rule_set, version FROM active_version",
                        (rs, i) -> Map.entry(rs.getString(1), rs.getInt(2)))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    public Optional<JsonNode> definition(String ruleSet, int version) {
        return jdbc.query("SELECT definition FROM rule_version WHERE rule_set = ? AND version = ?",
                (rs, i) -> read(rs.getString(1)), ruleSet, version).stream().findFirst();
    }

    public List<Version> versions(String ruleSet) {
        return jdbc.query("""
                SELECT r.version, a.version IS NOT NULL AS active, r.definition
                FROM rule_version r
                LEFT JOIN active_version a ON a.rule_set = r.rule_set AND a.version = r.version
                WHERE r.rule_set = ? ORDER BY r.version DESC""",
                (rs, i) -> new Version(rs.getInt(1), rs.getBoolean(2), read(rs.getString(3))), ruleSet);
    }

    private JsonNode read(String text) {
        try {
            return json.readTree(text);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
