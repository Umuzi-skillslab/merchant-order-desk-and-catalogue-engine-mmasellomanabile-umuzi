package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;

/**
 * GATE rule: the transaction's bank must be supported by at least one provider.
 * If it is not, routing stops with no provider and no fallback.
 */
public class BankSupportRule extends AbstractRoutingRule {

    private final RoutingConfig config;

    public BankSupportRule(int priority, RoutingConfig config) {
        super("BankSupportRule", priority, RuleType.GATE);
        this.config = config;
    }

    @Override
    public boolean matches(Transaction transaction) {
        return config.isBankSupported(transaction.getBank());
    }

    @Override
    public String failureReason(Transaction transaction) {
        return "bank '" + transaction.getBank() + "' is not supported by any provider";
    }
}
