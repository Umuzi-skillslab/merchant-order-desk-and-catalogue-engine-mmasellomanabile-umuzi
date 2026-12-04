package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.StandardRules;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Shared helpers for routing tests. The rule set (and its priorities: bank gate 10,
 * amount small 20, amount large 30, fallback 90) comes from production code, StandardRules.
 */
final class RoutingTestSupport {

    static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    private RoutingTestSupport() {
    }

    static List<RoutingRule> standardRules(RoutingConfig config) {
        return StandardRules.create(config);
    }

    static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, T0);
    }
}
