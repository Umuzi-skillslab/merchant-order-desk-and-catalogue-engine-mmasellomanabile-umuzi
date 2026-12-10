package com.paynestsystem.reporting;

import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.reliability.TransactionRecord;
import com.paynestsystem.reliability.TransactionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Builds a TransactionReport from whatever the store holds. Nothing is hard-coded or
 * kept in memory between calls, so the numbers always match the saved rows, and
 * running the same code on a fresh database file gives an empty (all zero) report.
 *
 * It reads the rows and adds them up in Java, which is simple and fine at this size.
 * (If the table grew very large, the same sums could move into SQL GROUP BY queries.)
 */
public class ReportGenerator {

    private final TransactionRecordStore store;

    public ReportGenerator(TransactionRecordStore store) {
        this.store = Objects.requireNonNull(store, "store is required");
    }

    /** Every saved attempt. */
    public TransactionReport generate() {
        return build(store.findAll(), null, null);
    }

    /** Attempts created at or after {@code fromInclusive} and strictly before {@code toExclusive}. */
    public TransactionReport generate(Instant fromInclusive, Instant toExclusive) {
        Objects.requireNonNull(fromInclusive, "from is required");
        Objects.requireNonNull(toExclusive, "to is required");
        if (!fromInclusive.isBefore(toExclusive)) {
            throw new IllegalArgumentException("from must be before to");
        }
        List<TransactionRecord> inWindow = store.findAll().stream()
                .filter(r -> !r.getCreatedAt().isBefore(fromInclusive) && r.getCreatedAt().isBefore(toExclusive))
                .toList();
        return build(inWindow, fromInclusive, toExclusive);
    }

    private static TransactionReport build(List<TransactionRecord> records, Instant from, Instant to) {
        Map<TransactionStatus, Integer> counts = new EnumMap<>(TransactionStatus.class);
        BigDecimal requested = money();
        BigDecimal completed = money();
        BigDecimal failed = money();
        BigDecimal inFlight = money();
        Map<String, Integer> providerCounts = new TreeMap<>();
        Map<String, BigDecimal> providerVolumes = new TreeMap<>();

        for (TransactionRecord record : records) {
            BigDecimal amount = record.getTransaction().getAmount();
            counts.merge(record.getStatus(), 1, Integer::sum);
            requested = requested.add(amount);
            switch (record.getStatus()) {
                case COMPLETED -> {
                    completed = completed.add(amount);
                    String provider = record.getProviderId() == null ? "UNKNOWN" : record.getProviderId();
                    providerCounts.merge(provider, 1, Integer::sum);
                    providerVolumes.merge(provider, amount, BigDecimal::add);
                }
                case FAILED -> failed = failed.add(amount);
                case PENDING, ROUTED -> inFlight = inFlight.add(amount);
            }
        }

        Map<String, TransactionReport.ProviderTotals> byProvider = new TreeMap<>();
        providerCounts.forEach((provider, count) ->
                byProvider.put(provider, new TransactionReport.ProviderTotals(count, providerVolumes.get(provider))));

        return new TransactionReport(from, to, records.size(), counts,
                requested, completed, failed, inFlight, byProvider);
    }

    private static BigDecimal money() {
        return new BigDecimal("0.00");
    }
}
