package com.gatekeeper.model;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Pricing tiers and the request limit each one gets. Keeping the tier and its
 * limit together means a key can never end up with a tier name that does not
 * match its rate limit.
 */
public enum Tier {
    FREE(100),
    PRO(1000),
    ENTERPRISE(10000);

    private final int rateLimit;

    Tier(int rateLimit) {
        this.rateLimit = rateLimit;
    }

    public int rateLimit() {
        return rateLimit;
    }

    /**
     * Parses a tier name case-insensitively. Blank or missing input means FREE;
     * anything else that is not a known tier is rejected.
     */
    public static Tier parse(String value) {
        if (value == null || value.isBlank()) {
            return FREE;
        }
        try {
            return Tier.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown tier '" + value + "'. Allowed: "
                    + Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", ")));
        }
    }
}
