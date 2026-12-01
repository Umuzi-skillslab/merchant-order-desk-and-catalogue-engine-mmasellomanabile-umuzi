package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskLevel;

import java.util.function.Consumer;

/**
 * Audit logger: writes ONE structured line per routing decision.
 *
 * Example line:
 * ROUTE_DECISION bank=FNB amount=300.00 time=2026-11-30T10:00:00Z provider=PROVIDER_A
 *   fallback=false risk=LOW rules=[BankSupportRule:MATCH, AmountRule-SMALL:MATCH, AmountRule-LARGE:NO_MATCH]
 *   reason="Routed to PROVIDER_A: matched [AmountRule-SMALL]"
 *
 * The output target is injectable so tests can capture the line.
 */
public class DecisionLogger {

    private final Consumer<String> output;

    /** Logs to the console. */
    public DecisionLogger() {
        this(System.out::println);
    }

    /** Logs to any consumer (e.g. a list in a test). */
    public DecisionLogger(Consumer<String> output) {
        this.output = output;
    }

    public void log(Transaction transaction, RouteDecision decision, RiskLevel risk) {
        output.accept(format(transaction, decision, risk));
    }

    /** Builds the audit line without printing it. */
    public String format(Transaction transaction, RouteDecision decision, RiskLevel risk) {
        String provider = decision.getSelectedProvider() == null
                ? "NONE"
                : decision.getSelectedProvider().getId();
        return "ROUTE_DECISION"
                + " bank=" + transaction.getBank()
                + " amount=" + transaction.getAmount().toPlainString()
                + " time=" + transaction.getTimestamp()
                + " provider=" + provider
                + " fallback=" + decision.isFallbackUsed()
                + " risk=" + (risk == null ? "N/A" : risk)
                + " rules=" + decision.getAppliedRules()
                + " reason=\"" + decision.getReason() + "\"";
    }
}