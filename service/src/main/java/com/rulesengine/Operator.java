package com.rulesengine;

import java.math.BigDecimal;
import java.util.Set;

public enum Operator {
    EQ, NE, GT, GTE, LT, LTE, IN;

    boolean test(String field, Object actual, Object expected) {
        return switch (this) {
            case EQ -> same(actual, expected);
            case NE -> !same(actual, expected);
            case GT -> compare(field, actual, expected) > 0;
            case GTE -> compare(field, actual, expected) >= 0;
            case LT -> compare(field, actual, expected) < 0;
            case LTE -> compare(field, actual, expected) <= 0;
            case IN -> ((Set<?>) expected).contains(normalise(actual));
        };
    }

    private static boolean same(Object actual, Object expected) {
        return normalise(actual).equals(expected);
    }

    private static int compare(String field, Object actual, Object expected) {
        if (normalise(actual) instanceof BigDecimal number) return number.compareTo((BigDecimal) expected);
        throw new InvalidFactsException("Field must be a number: " + field);
    }

    /** Money is never a double, and 100, 100.0 and 1e2 must be equal and hash the same. */
    static Object normalise(Object value) {
        return value instanceof Number n ? new BigDecimal(n.toString()).stripTrailingZeros() : value;
    }
}
