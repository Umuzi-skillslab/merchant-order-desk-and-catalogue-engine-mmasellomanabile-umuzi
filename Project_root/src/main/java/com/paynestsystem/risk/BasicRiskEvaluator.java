package com.paynestsystem.risk;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

import java.math.BigDecimal;
import java.util.Objects;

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
 * Assessing the SAME Transaction object again does not add a second attempt
 * (the history ignores a repeat of the same instance), so re-scoring is safe.
 */
public class BasicRiskEvaluator implements RiskEvaluator {

    private final RoutingConfig config;
    private final TransactionHistory history;

    public BasicRiskEvaluator(RoutingConfig config, TransactionHistory history) {
        this.config = Objects.requireNonNull(config, "config is required");
        this.history = Objects.requireNonNull(history, "history is required");
        config.validate();
    }

    @Override
    public RiskAssessment assess(Transaction transaction) {
        history.record(transaction);
        int attempts = history.countInWindow(
                transaction.getBank(), transaction.getTimestamp(), config.getVelocityWindow());

        RiskLevel byAmount = amountTier(transaction.getAmount());
        RiskLevel byVelocity = velocityTier(attempts);
        RiskLevel level = byAmount.compareTo(byVelocity) >= 0 ? byAmount : byVelocity;

        String reason = "amount " + transaction.getAmount().toPlainString() + " -> " + byAmount
                + " (medium >= " + config.getMediumRiskAmount().toPlainString()
                + ", high >= " + config.getHighRiskAmount().toPlainString() + "); "
                + attempts + " attempt(s) from " + transaction.getBank()
                + " in " + config.getVelocityWindow() + " -> " + byVelocity
                + " (medium >= " + config.getVelocityMediumCount()
                + ", high >= " + config.getVelocityHighCount() + "); higher signal wins: " + level;
        return new RiskAssessment(level, byAmount, byVelocity, attempts, reason);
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
