package com.paynestsystem.rules;

import com.paynestsystem.domain.Transaction;

import java.util.Optional;

/**
 * A routing policy rule. Rules decide; the engine orchestrates; providers process.
 */
public interface RoutingRule {

    /** Identifier recorded in the audit trail. */
    String name();

    /** Lower numbers run FIRST. */
    int priority();

    /** What job this rule does (gate, primary or fallback). */
    RuleType type();

    /** @return true if this rule applies to the transaction */
    boolean matches(Transaction transaction);

    /** Provider id this rule points to when it matches; empty for gate rules. */
    default Optional<String> providerId() {
        return Optional.empty();
    }

    /**
     * Human-readable reason used by the engine when this rule is a GATE that
     * did not match. Each gate describes its own failure, so the engine never
     * hard-codes bank wording and new gates (currency, limits...) read correctly.
     */
    default String failureReason(Transaction transaction) {
        return name() + " did not match";
    }
}
