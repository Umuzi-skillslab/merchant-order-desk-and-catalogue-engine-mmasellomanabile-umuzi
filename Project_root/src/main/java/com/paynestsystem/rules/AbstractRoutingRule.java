package com.paynestsystem.rules;

/**
 * Shared wiring for rules: name, priority and type.
 */
public abstract class AbstractRoutingRule implements RoutingRule {

    private final String name;
    private final int priority;
    private final RuleType type;

    protected AbstractRoutingRule(String name, int priority, RuleType type) {
        this.name = name;
        this.priority = priority;
        this.type = type;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public RuleType type() {
        return type;
    }
}