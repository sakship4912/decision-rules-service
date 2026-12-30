package com.rulesengine;

import java.util.List;
import java.util.Map;

/** One compiled version of a rule set. Rules run in order and the first match decides. */
public record RuleSet(int version, String defaultOutcome, List<Rule> rules) {

    public record Rule(String id, String outcome, String reason, Condition when) {}

    public record Result(String outcome, String ruleId, String reason, int version) {}

    public Result evaluate(Map<String, Object> facts) {
        for (Rule rule : rules) {
            if (rule.when().matches(facts)) return new Result(rule.outcome(), rule.id(), rule.reason(), version);
        }
        return new Result(defaultOutcome, null, "No rule matched", version);
    }
}
