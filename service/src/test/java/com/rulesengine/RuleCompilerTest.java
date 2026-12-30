package com.rulesengine;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleCompilerTest {
    private final RuleCompiler compiler = new RuleCompiler();

    private RuleSet compile(String rules) throws Exception {
        return compiler.compile(1, new ObjectMapper().readTree("{\"defaultOutcome\":\"APPROVE\",\"rules\":[" + rules + "]}"));
    }

    private static String rule(String id, String outcome, String when) {
        return "{\"id\":\"%s\",\"outcome\":\"%s\",\"reason\":\"r\",\"when\":%s}".formatted(id, outcome, when);
    }

    @ParameterizedTest
    @CsvSource({"GT,100,false", "GT,100.01,true", "GTE,100,true", "GTE,99.99,false", "LT,99.99,true", "LT,100,false",
            "LTE,100,true", "LTE,100.01,false", "EQ,100.0,true", "EQ,101,false", "NE,101,true", "NE,1e2,false"})
    void comparesNumbersAtTheBoundary(String op, Double actual, boolean matches) throws Exception {
        RuleSet rules = compile(rule("a", "DECLINE", "{\"field\":\"amount\",\"op\":\"" + op + "\",\"value\":100}"));
        assertThat(rules.evaluate(Map.of("amount", actual)).outcome()).isEqualTo(matches ? "DECLINE" : "APPROVE");
    }

    @Test
    void firstMatchingRuleDecides() throws Exception {
        String big = "{\"field\":\"amount\",\"op\":\"GT\",\"value\":10}";
        RuleSet rules = compile(rule("first", "REVIEW", big) + "," + rule("second", "DECLINE", big));
        assertThat(rules.evaluate(Map.of("amount", 11)).ruleId()).isEqualTo("first");
    }

    @Test
    void combinesAllAnyAndIn() throws Exception {
        RuleSet rules = compile(rule("a", "DECLINE", """
                {"all":[{"field":"amount","op":"GT","value":10},
                        {"any":[{"field":"country","op":"IN","value":["XX","YY"]},{"field":"vip","op":"EQ","value":false}]}]}"""));
        assertThat(rules.evaluate(Map.of("amount", 11, "country", "XX", "vip", true)).outcome()).isEqualTo("DECLINE");
        assertThat(rules.evaluate(Map.of("amount", 11, "country", "IN", "vip", false)).outcome()).isEqualTo("DECLINE");
        assertThat(rules.evaluate(Map.of("amount", 11, "country", "IN", "vip", true)).outcome()).isEqualTo("APPROVE");
        assertThat(rules.evaluate(Map.of("amount", 9, "country", "XX", "vip", false)).outcome()).isEqualTo("APPROVE");
    }

    @Test
    void missingOrWrongFactsAreAnErrorNotAnApproval() throws Exception {
        RuleSet rules = compile(rule("a", "DECLINE", "{\"field\":\"amount\",\"op\":\"GT\",\"value\":10}"));
        assertThatThrownBy(() -> rules.evaluate(Map.of())).isInstanceOf(InvalidFactsException.class);
        assertThatThrownBy(() -> rules.evaluate(Map.of("amount", "lots"))).isInstanceOf(InvalidFactsException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"field\":\"a\",\"op\":\"LIKE\",\"value\":1}", "{\"field\":\"a\",\"op\":\"GT\",\"value\":\"ten\"}",
            "{\"field\":\"a\",\"op\":\"IN\",\"value\":[]}", "{\"all\":[]}", "{\"op\":\"EQ\",\"value\":1}"})
    void rejectsBadConditions(String when) {
        assertThatThrownBy(() -> compile(rule("a", "DECLINE", when))).isInstanceOf(InvalidRuleException.class);
    }

    @Test
    void rejectsDuplicateIdsAndUnknownOutcomes() {
        String when = "{\"field\":\"a\",\"op\":\"EQ\",\"value\":1}";
        assertThatThrownBy(() -> compile(rule("a", "REVIEW", when) + "," + rule("a", "DECLINE", when)))
                .hasMessageContaining("Duplicate");
        assertThatThrownBy(() -> compile(rule("a", "MAYBE", when))).hasMessageContaining("Unknown outcome");
    }
}
