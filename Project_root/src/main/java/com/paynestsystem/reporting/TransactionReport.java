package com.paynestsystem.reporting;

import com.paynestsystem.reliability.TransactionStatus;
import com.paynestsystem.util.MoneyFormat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * A morning stand-up snapshot built ONLY from saved rows.
 *
 * Exact definitions (one row = one idempotency key; replays never add a row):
 *  - totalAttempts      rows created inside the window (from inclusive, to exclusive; null = open ended)
 *  - countByStatus      rows per status; all four statuses are always present, 0 when none
 *  - finished           COMPLETED + FAILED rows (the attempts that have an outcome: our throughput)
 *  - failureRatePercent FAILED / finished x 100, to 1 decimal; 0.0 when nothing has finished
 *  - completedVolume    sum of amounts of COMPLETED rows only: the Rand that actually moved.
 *                       A FAILED, ROUTED or PENDING row is NEVER included in this number.
 *  - failedVolume       sum of amounts of FAILED rows
 *  - inFlightVolume     sum of amounts of PENDING and ROUTED rows (no outcome yet)
 *  - requestedVolume    sum of amounts of every row (= completed + failed + in flight)
 *  - completedByProvider COMPLETED rows grouped by the provider that took the payment
 */
public record TransactionReport(Instant from,
                                Instant to,
                                int totalAttempts,
                                Map<TransactionStatus, Integer> countByStatus,
                                BigDecimal requestedVolume,
                                BigDecimal completedVolume,
                                BigDecimal failedVolume,
                                BigDecimal inFlightVolume,
                                Map<String, ProviderTotals> completedByProvider) {

    /** What one provider paid out: how many COMPLETED payments and their Rand total. */
    public record ProviderTotals(int completedCount, BigDecimal completedVolume) {
    }

    public TransactionReport {
        EnumMap<TransactionStatus, Integer> counts = new EnumMap<>(TransactionStatus.class);
        for (TransactionStatus status : TransactionStatus.values()) {
            counts.put(status, countByStatus.getOrDefault(status, 0));
        }
        countByStatus = Collections.unmodifiableMap(counts);
        completedByProvider = Collections.unmodifiableMap(new TreeMap<>(completedByProvider));
    }

    public int count(TransactionStatus status) {
        return countByStatus.get(status);
    }

    public int finishedCount() {
        return count(TransactionStatus.COMPLETED) + count(TransactionStatus.FAILED);
    }

    public int failureCount() {
        return count(TransactionStatus.FAILED);
    }

    public BigDecimal failureRatePercent() {
        int finished = finishedCount();
        if (finished == 0) {
            return new BigDecimal("0.0");
        }
        return BigDecimal.valueOf(failureCount())
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(finished), 1, RoundingMode.HALF_UP);
    }

    /** Plain text a person can read out at a stand-up. */
    public String toStandUpText() {
        StringBuilder text = new StringBuilder();
        text.append("PayNest payment report (").append(windowText()).append(")\n");
        text.append("Attempts received: ").append(totalAttempts)
                .append(" (one per idempotency key; replays are not counted)\n");
        text.append("By status: PENDING ").append(count(TransactionStatus.PENDING))
                .append(", ROUTED ").append(count(TransactionStatus.ROUTED))
                .append(", COMPLETED ").append(count(TransactionStatus.COMPLETED))
                .append(", FAILED ").append(count(TransactionStatus.FAILED)).append('\n');
        text.append("Finished: ").append(finishedCount())
                .append(" | Failed: ").append(failureCount())
                .append(" (").append(failureRatePercent().toPlainString()).append("%)\n");
        text.append("Paid out (COMPLETED only): ").append(MoneyFormat.rands(completedVolume)).append('\n');
        text.append("Failed volume: ").append(MoneyFormat.rands(failedVolume)).append('\n');
        text.append("In flight (PENDING + ROUTED): ").append(MoneyFormat.rands(inFlightVolume)).append('\n');
        text.append("Requested in total: ").append(MoneyFormat.rands(requestedVolume)).append('\n');
        text.append("Completed by provider:");
        if (completedByProvider.isEmpty()) {
            text.append(" none");
        }
        for (Map.Entry<String, ProviderTotals> entry : completedByProvider.entrySet()) {
            text.append("\n  ").append(entry.getKey()).append(": ")
                    .append(entry.getValue().completedCount()).append(" payment(s), ")
                    .append(MoneyFormat.rands(entry.getValue().completedVolume()));
        }
        return text.toString();
    }

    private String windowText() {
        if (from == null && to == null) {
            return "all saved attempts";
        }
        return "created from " + from + " until " + to;
    }
}
