package com.paynestsystem.risk;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import java.math.BigDecimal;

/**
 * Risk is derived from two stated signals; the HIGHER of the two wins.
 *
 * 1. Amount tier (RoutingConfig):
 *      amount >= highRiskAmount    -> HIGH
 *      amount >= mediumRiskAmount  -> MEDIUM
 *      otherwise                   -> LOW
 *
 * 2. Velocity: attempts for the same bank inside velocityWindow, counting the
 *    current attempt:
 *      count >= velocityHighCount    -> HIGH
 *      count >= velocityMediumCount  -> MEDIUM
 *      otherwise                     -> LOW
 *
 * Every attempt is recorded in the history, so later attempts see it.
 */
public class BasicRiskEvaluator implements RiskEvaluator {

    private final RoutingConfig config;
    private final TransactionHistory history;

    public BasicRiskEvaluator(RoutingConfig config, TransactionHistory history) {
        this.config = config;
        this.history = history;
    }

    @Override
    public RiskLevel evaluate(Transaction transaction) {
        history.record(transaction);
        int attempts = history.countInWindow(
                transaction.getBank(), transaction.getTimestamp(), config.getVelocityWindow());

        RiskLevel byAmount = amountTier(transaction.getAmount());
        RiskLevel byVelocity = velocityTier(attempts);
        return byAmount.compareTo(byVelocity) >= 0 ? byAmount : byVelocity;
    }

    private RiskLevel amountTier(BigDecimal amount) {
        if (amount.compareTo(config.getHighRiskAmount()) >= 0) {
            return RiskLevel.HIGH;
        }
        if (amount.compareTo(config.getMediumRiskAmount()) >= 0) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    private RiskLevel velocityTier(int attempts) {
        if (attempts >= config.getVelocityHighCount()) {
            return RiskLevel.HIGH;
        }
        if (attempts >= config.getVelocityMediumCount()) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }
}