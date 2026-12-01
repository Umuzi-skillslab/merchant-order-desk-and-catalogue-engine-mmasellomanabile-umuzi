package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import java.util.Optional;

/**
 * PRIMARY rule keyed on amount.
 * SMALL band: amount <= smallAmountMax  -> smallAmountProviderId
 * LARGE band: amount >  smallAmountMax  -> largeAmountProviderId
 * The boundary value itself (exactly smallAmountMax) is SMALL.
 */
public class AmountRoutingRule extends AbstractRoutingRule {

    public enum Band { SMALL, LARGE }

    private final RoutingConfig config;
    private final Band band;

    private AmountRoutingRule(int priority, RoutingConfig config, Band band) {
        super("AmountRule-" + band, priority, RuleType.PRIMARY);
        this.config = config;
        this.band = band;
    }

    public static AmountRoutingRule small(int priority, RoutingConfig config) {
        return new AmountRoutingRule(priority, config, Band.SMALL);
    }

    public static AmountRoutingRule large(int priority, RoutingConfig config) {
        return new AmountRoutingRule(priority, config, Band.LARGE);
    }

    @Override
    public boolean matches(Transaction transaction) {
        int cmp = transaction.getAmount().compareTo(config.getSmallAmountMax());
        return band == Band.SMALL ? cmp <= 0 : cmp > 0;
    }

    @Override
    public Optional<String> providerId() {
        return Optional.of(band == Band.SMALL
                ? config.getSmallAmountProviderId()
                : config.getLargeAmountProviderId());
    }
}