package qa;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Creates each test's own rule set and removes it afterwards.
 * Every name starts with PREFIX, so tests can run at the same time and leftovers are easy to find.
 */
final class TestData {
    static final String PREFIX = "qa-";
    private static final String BASELINE_SET = "payments";

    private TestData() {}

    static String newName() { return PREFIX + UUID.randomUUID(); }

    static Map<String, Object> rule(String id, String outcome, String field, String op, Object value) {
        return Map.of("id", id, "outcome", outcome, "reason", "Reason for " + id,
                "when", Map.of("field", field, "op", op, "value", value));
    }

    static Map<String, Object> definition(String defaultOutcome, List<?> rules) {
        return Map.of("defaultOutcome", defaultOutcome, "rules", rules);
    }

    /** Puts the rule set that the web page uses back to version 1, as installed. */
    static void resetPageRules() throws SQLException {
        update("UPDATE active_version SET version = 1 WHERE rule_set = ?", BASELINE_SET);
        update("DELETE FROM rule_version WHERE rule_set = ? AND version > 1", BASELINE_SET);
    }

    static void remove(String ruleSet) throws SQLException {
        for (String table : List.of("decision", "active_version", "rule_version"))
            update("DELETE FROM " + table + " WHERE rule_set = ?", ruleSet);
    }

    static int count(String table, String ruleSetPattern) throws SQLException {
        try (Connection db = Environment.database();
             PreparedStatement query = db.prepareStatement("SELECT count(*) FROM " + table + " WHERE rule_set LIKE ?")) {
            query.setString(1, ruleSetPattern);
            try (ResultSet rows = query.executeQuery()) {
                rows.next();
                return rows.getInt(1);
            }
        }
    }

    private static void update(String sql, String ruleSet) throws SQLException {
        try (Connection db = Environment.database(); PreparedStatement statement = db.prepareStatement(sql)) {
            statement.setString(1, ruleSet);
            statement.executeUpdate();
        }
    }
}
