package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;

import java.util.List;

/**
 * Production wiring of the standard rule set and the ONLY place rule priorities are defined.
 * Lower number runs first. Gaps of 10 leave room to slot new rules in between
 * (for example a Provider C amount tier at priority 25) without renumbering.
 */
public final class StandardRules {

    /** Gate first: an unsupported bank must stop routing before any provider is considered. */
    public static final int BANK_GATE_PRIORITY = 10;
    public static final int AMOUNT_SMALL_PRIORITY = 20;
    public static final int AMOUNT_LARGE_PRIORITY = 30;
    public static final int AMOUNT_TOP_TIER_PRIORITY = 25;
    /** Fallback last: only consulted when no primary provider qualifies. */
    public static final int FALLBACK_PRIORITY = 90;

    private StandardRules() {
    }

    public static List<RoutingRule> create(RoutingConfig config) {
        return List.of(
                new BankSupportRule(BANK_GATE_PRIORITY, config),
                AmountRoutingRule.small(AMOUNT_SMALL_PRIORITY, config),
                AmountRoutingRule.large(AMOUNT_LARGE_PRIORITY, config),
                new FallbackRule(FALLBACK_PRIORITY, config));
    }
}
