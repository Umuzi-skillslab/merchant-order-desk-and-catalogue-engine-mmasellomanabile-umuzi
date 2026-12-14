package com.paynestsystem.risk;

/**
 * A risk level together with the inputs that produced it, so the level is
 * derivable and reviewable (not just a bare label).
 *
 * @param level        final level: the higher of the two signals
 * @param amountTier   level from the amount alone
 * @param velocityTier level from the recent attempt count alone
 * @param attempts     attempts from the same bank inside the window, including this one
 * @param reason       one readable sentence stating the inputs and thresholds used
 */
public record RiskAssessment(RiskLevel level,
                             RiskLevel amountTier,
                             RiskLevel velocityTier,
                             int attempts,
                             String reason) {
}
