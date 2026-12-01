package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import java.util.Optional;

/**
 * FALLBACK rule: only consulted when the bank is supported but no primary
 * provider qualified. Matches when the configured fallback provider supports the bank.
 */
public class FallbackRule extends AbstractRoutingRule {

    private final RoutingConfig config;

    public FallbackRule(int priority, RoutingConfig config) {
        super("FallbackRule", priority, RuleType.FALLBACK);
        this.config = config;
    }

    @Override
    public boolean matches(Transaction transaction) {
        return config.providerSupportsBank(config.getFallbackProviderId(), transaction.getBank());
    }

    @Override
    public Optional<String> providerId() {
        return Optional.of(config.getFallbackProviderId());
    }
}