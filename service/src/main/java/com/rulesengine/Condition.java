package com.rulesengine;

import java.util.List;
import java.util.Map;

/** A compiled test on the facts of one request. Immutable, so many threads can share it. */
public sealed interface Condition {

    boolean matches(Map<String, Object> facts);

    record All(List<Condition> parts) implements Condition {
        public boolean matches(Map<String, Object> facts) {
            for (Condition part : parts) if (!part.matches(facts)) return false;
            return true;
        }
    }

    record Any(List<Condition> parts) implements Condition {
        public boolean matches(Map<String, Object> facts) {
            for (Condition part : parts) if (part.matches(facts)) return true;
            return false;
        }
    }

    record Compare(String field, Operator op, Object expected) implements Condition {
        public boolean matches(Map<String, Object> facts) {
            Object actual = facts.get(field);
            // A missing field must never silently approve or decline: the caller gets a clear error.
            if (actual == null) throw new InvalidFactsException("Missing field: " + field);
            return op.test(field, actual, expected);
        }
    }
}
