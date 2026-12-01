package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.rules.AmountRoutingRule;
import com.paynestsystem.rules.BankSupportRule;
import com.paynestsystem.rules.FallbackRule;
import com.paynestsystem.rules.RoutingRule;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Shared helpers for routing tests.
 * Priorities (lower runs first): bank gate 10, amount small 20, amount large 30, fallback 90.
 */
final class RoutingTestSupport {

    static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    private RoutingTestSupport() {
    }

    static List<RoutingRule> standardRules(RoutingConfig config) {
        return List.of(
                new BankSupportRule(10, config),
                AmountRoutingRule.small(20, config),
                AmountRoutingRule.large(30, config),
                new FallbackRule(90, config));
    }

    static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, T0);
    }
}