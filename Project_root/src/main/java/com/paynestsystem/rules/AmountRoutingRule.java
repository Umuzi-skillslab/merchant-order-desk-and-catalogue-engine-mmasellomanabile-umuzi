package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * PRIMARY rule keyed on amount: when the amount test passes, the rule points at one provider.
 *
 * The two standard bands come from RoutingConfig:
 *   SMALL: amount <= smallAmountMax -> smallAmountProviderId (exactly smallAmountMax is SMALL)
 *   LARGE: amount >  smallAmountMax -> largeAmountProviderId
 *
 * A new tier (e.g. a Provider C band) is a new instance built with the public
 * constructor, with its own predicate and provider id. No existing class changes.
 */
public class AmountRoutingRule extends AbstractRoutingRule {

    public static final String SMALL_NAME = "AmountRule-SMALL";
    public static final String LARGE_NAME = "AmountRule-LARGE";

    public static final String TOP_TIER_NAME = "AmountRule-TOP-TIER";
    private final Predicate<BigDecimal> amountTest;
    private final Supplier<String> providerId;

    public AmountRoutingRule(String name, int priority,
                             Predicate<BigDecimal> amountTest, Supplier<String> providerId) {
        super(name, priority, RuleType.PRIMARY);
        this.amountTest = amountTest;
        this.providerId = providerId;
    }

    public static AmountRoutingRule small(int priority, RoutingConfig config) {
        return new AmountRoutingRule(SMALL_NAME, priority,
                amount -> amount.compareTo(config.getSmallAmountMax()) <= 0,
                config::getSmallAmountProviderId);
    }

    public static AmountRoutingRule large(int priority, RoutingConfig config) {
        return new AmountRoutingRule(LARGE_NAME, priority,
                amount -> amount.compareTo(config.getSmallAmountMax()) > 0,
                config::getLargeAmountProviderId);
    }

    public static AmountRoutingRule topTier(int priority, RoutingConfig config) {
    return new AmountRoutingRule(TOP_TIER_NAME, priority,
            amount -> amount.compareTo(config.getTopTierAmountMin()) > 0,
            config::getTopTierProviderId);
    }

    @Override
    public boolean matches(Transaction transaction) {
        return amountTest.test(transaction.getAmount());
    }

    @Override
    public Optional<String> providerId() {
        return Optional.ofNullable(providerId.get());
    }
}
