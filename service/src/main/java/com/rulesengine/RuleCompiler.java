package com.rulesengine;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Turns a JSON definition into objects, and rejects mistakes before they can be saved or published. */
@Component
public class RuleCompiler {
    private static final Set<String> OUTCOMES = Set.of("APPROVE", "REVIEW", "DECLINE");
    private static final int MAX_DEPTH = 10;

    public RuleSet compile(int version, JsonNode definition) {
        String fallback = outcome(definition, "defaultOutcome");
        JsonNode rules = definition.path("rules");
        if (!rules.isArray()) throw new InvalidRuleException("rules must be a list");
        Set<String> ids = new HashSet<>();
        List<RuleSet.Rule> compiled = new ArrayList<>();
        for (JsonNode rule : rules) {
            String id = text(rule, "id");
            if (!ids.add(id)) throw new InvalidRuleException("Duplicate rule id: " + id);
            compiled.add(new RuleSet.Rule(id, outcome(rule, "outcome"), text(rule, "reason"),
                    condition(rule.path("when"), 0)));
        }
        return new RuleSet(version, fallback, List.copyOf(compiled));
    }

    private Condition condition(JsonNode node, int depth) {
        if (depth > MAX_DEPTH) throw new InvalidRuleException("Conditions are nested too deeply");
        if (node.has("all")) return new Condition.All(parts(node.get("all"), depth));
        if (node.has("any")) return new Condition.Any(parts(node.get("any"), depth));
        String field = text(node, "field");
        Operator op;
        try {
            op = Operator.valueOf(text(node, "op"));
        } catch (IllegalArgumentException e) {
            throw new InvalidRuleException("Unknown operator: " + node.path("op").asText());
        }
        return new Condition.Compare(field, op, expected(field, op, node.path("value")));
    }

    private List<Condition> parts(JsonNode nodes, int depth) {
        if (!nodes.isArray() || nodes.isEmpty()) throw new InvalidRuleException("all/any needs a non-empty list");
        List<Condition> parts = new ArrayList<>();
        for (JsonNode node : nodes) parts.add(condition(node, depth + 1));
        return List.copyOf(parts);
    }

    private Object expected(String field, Operator op, JsonNode value) {
        if (op == Operator.IN) {
            if (!value.isArray() || value.isEmpty()) throw new InvalidRuleException("IN needs a non-empty list: " + field);
            Set<Object> values = new HashSet<>();
            for (JsonNode item : value) values.add(scalar(field, item));
            return Set.copyOf(values);
        }
        if (op != Operator.EQ && op != Operator.NE && !value.isNumber())
            throw new InvalidRuleException(op + " needs a number: " + field);
        return scalar(field, value);
    }

    private Object scalar(String field, JsonNode value) {
        if (value.isNumber()) return Operator.normalise(value.decimalValue());
        if (value.isTextual()) return value.asText();
        if (value.isBoolean()) return value.asBoolean();
        throw new InvalidRuleException("Unsupported value for field: " + field);
    }

    private String outcome(JsonNode node, String name) {
        String value = text(node, name);
        if (!OUTCOMES.contains(value)) throw new InvalidRuleException("Unknown outcome: " + value);
        return value;
    }

    private String text(JsonNode node, String name) {
        JsonNode value = node.path(name);
        if (!value.isTextual() || value.asText().isBlank()) throw new InvalidRuleException("Missing text: " + name);
        return value.asText();
    }
}
