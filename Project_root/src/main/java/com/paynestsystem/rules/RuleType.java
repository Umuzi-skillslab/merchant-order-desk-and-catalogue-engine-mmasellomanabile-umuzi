package com.paynestsystem.rules;

/**
 * The job a rule does in the routing flow.
 * GATE     - must pass or routing stops (e.g. bank is supported).
 * PRIMARY  - points at the provider that should normally handle the payment.
 * FALLBACK - only consulted when no primary provider qualifies.
 */
public enum RuleType {
    GATE,
    PRIMARY,
    FALLBACK
}