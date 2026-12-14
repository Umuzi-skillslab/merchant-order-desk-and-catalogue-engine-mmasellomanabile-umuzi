package com.paynestsystem.reliability;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle of one saved payment attempt (the "status grammar").
 *
 * PENDING -> ROUTED -> COMPLETED
 *    \          \
 *     +----------+--> FAILED
 *
 * COMPLETED and FAILED are final. This is what stops reporting from ever
 * calling a FAILED row a success: a final row can never change again.
 */
public enum TransactionStatus {
    /** Saved, nothing decided yet. */
    PENDING,
    /** Routing and risk done, a provider has been chosen. */
    ROUTED,
    /** Provider accepted the payment. Final. */
    COMPLETED,
    /** Rejected or errored (gate, risk, provider, I/O). Final. */
    FAILED;

    public Set<TransactionStatus> allowedNext() {
        return switch (this) {
            case PENDING -> EnumSet.of(ROUTED, FAILED);
            case ROUTED -> EnumSet.of(COMPLETED, FAILED);
            case COMPLETED, FAILED -> EnumSet.noneOf(TransactionStatus.class);
        };
    }

    public boolean canMoveTo(TransactionStatus next) {
        return allowedNext().contains(next);
    }

    public boolean isFinal() {
        return allowedNext().isEmpty();
    }
}
