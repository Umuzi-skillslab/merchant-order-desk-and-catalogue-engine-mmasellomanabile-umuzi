package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskLevel;

import java.util.function.Consumer;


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

    public void log(Transaction transaction, RouteDecision decision, RiskAssessment assessment) {
        output.accept(format(transaction, decision, assessment));
    }

    /** Builds the audit line without printing it. */
    public String format(Transaction transaction, RouteDecision decision, RiskLevel risk) {
        return build(transaction, decision, risk == null ? "N/A" : risk.name(), null);
    }

    /** Builds the audit line, including the risk inputs, without printing it. */
    public String format(Transaction transaction, RouteDecision decision, RiskAssessment assessment) {
        return build(transaction, decision, assessment.level().name(), assessment.reason());
    }

    private String build(Transaction transaction, RouteDecision decision, String risk, String riskReason) {
        String provider = decision.getSelectedProvider() == null
                ? "NONE"
                : clean(decision.getSelectedProvider().getId());
        String line = "ROUTE_DECISION"
                + " bank=\"" + clean(transaction.getBank()) + "\""
                + " amount=" + transaction.getAmount().toPlainString()
                + " time=" + transaction.getTimestamp()
                + " provider=" + provider
                + " fallback=" + decision.isFallbackUsed()
                + " risk=" + risk
                + " rules=[" + String.join(", ", decision.getAppliedRules().stream().map(DecisionLogger::clean).toList()) + "]"
                + " reason=\"" + clean(decision.getReason()) + "\"";
        if (riskReason != null) {
            line += " riskReason=\"" + clean(riskReason) + "\"";
        }
        return line;
    }

    /** Escapes quotes/backslashes and replaces control characters, keeping the entry on one line. */
    static String clean(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (Character.isISOControl(c)) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
