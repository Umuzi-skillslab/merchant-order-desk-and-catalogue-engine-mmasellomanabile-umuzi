package com.paynestsystem.reporting;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.InMemoryTransactionRecordStore;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.reliability.PipelinePolicy;
import com.paynestsystem.reliability.ReliableTransactionPipeline;
import com.paynestsystem.reliability.TransactionRecord;
import com.paynestsystem.reliability.TransactionStatus;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.rules.StandardRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reports checked against a small, fully controlled set of saved rows:
 *
 *   COMPLETED  300.00    PROVIDER_A      FAILED   100.00  (provider declined)
 *   COMPLETED  450.50    PROVIDER_A      FAILED   999.99  (no provider)
 *   COMPLETED  25000.00  PROVIDER_B      ROUTED   200.00
 *                                        PENDING   50.00
 */
class ReportGeneratorTest {

    private static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");

    private TransactionRecordStore store;
    private ReportGenerator reports;

    @BeforeEach
    void setUp() {
        store = new InMemoryTransactionRecordStore();
        reports = new ReportGenerator(store);
    }

    // ---- fixture helpers --------------------------------------------------------

    private TransactionRecord pending(String key, String amount, Instant created) {
        return TransactionRecord.pending(key, new Transaction(new BigDecimal(amount), "FNB", created), created);
    }

    private void addCompleted(String key, String amount, String provider, Instant created) {
        TransactionRecord r = pending(key, amount, created);
        r.markRouted(provider, "routed", RiskLevel.LOW, "low", created.plusSeconds(1));
        r.markCompleted(created.plusSeconds(2));
        store.save(r);
    }

    private void addFailed(String key, String amount, String reason, Instant created) {
        TransactionRecord r = pending(key, amount, created);
        r.markFailed(reason, created.plusSeconds(1));
        store.save(r);
    }

    private void addRouted(String key, String amount, Instant created) {
        TransactionRecord r = pending(key, amount, created);
        r.markRouted("PROVIDER_B", "routed", RiskLevel.LOW, "low", created.plusSeconds(1));
        store.save(r);
    }

    private void addPending(String key, String amount, Instant created) {
        store.save(pending(key, amount, created));
    }

    private void loadFixture() {
        addCompleted("c1", "300.00", "PROVIDER_A", T0);
        addCompleted("c2", "450.50", "PROVIDER_A", T0.plusSeconds(10));
        addCompleted("c3", "25000.00", "PROVIDER_B", T0.plusSeconds(20));
        addFailed("f1", "100.00", "Provider PROVIDER_A declined the payment", T0.plusSeconds(30));
        addFailed("f2", "999.99", "No provider chosen", T0.plusSeconds(40));
        addRouted("r1", "200.00", T0.plusSeconds(50));
        addPending("p1", "50.00", T0.plusSeconds(60));
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "expected " + expected + " but was " + actual);
    }

    // ---- the numbers ------------------------------------------------------------

    @Test
    void anEmptyDatabaseGivesAnAllZeroReport() {
        TransactionReport report = reports.generate();

        assertEquals(0, report.totalAttempts());
        for (TransactionStatus status : TransactionStatus.values()) {
            assertEquals(0, report.count(status));
        }
        assertMoney("0.00", report.requestedVolume());
        assertMoney("0.00", report.completedVolume());
        assertMoney("0.00", report.failedVolume());
        assertMoney("0.00", report.inFlightVolume());
        assertEquals(0, report.finishedCount());
        assertEquals("0.0", report.failureRatePercent().toPlainString());
        assertTrue(report.completedByProvider().isEmpty());
    }

    @Test
    void countsEveryStatusFromTheSavedRows() {
        loadFixture();
        TransactionReport report = reports.generate();

        assertEquals(7, report.totalAttempts());
        assertEquals(1, report.count(TransactionStatus.PENDING));
        assertEquals(1, report.count(TransactionStatus.ROUTED));
        assertEquals(3, report.count(TransactionStatus.COMPLETED));
        assertEquals(2, report.count(TransactionStatus.FAILED));
        assertEquals(5, report.finishedCount());
        assertEquals(2, report.failureCount());
    }

    @Test
    void completedVolumeNeverIncludesFailedOrUnfinishedRows() {
        loadFixture();
        TransactionReport report = reports.generate();

        // 300.00 + 450.50 + 25000.00 only; the 100.00, 999.99, 200.00 and 50.00 rows are not in it
        assertMoney("25750.50", report.completedVolume());
    }

    @Test
    void failedAndInFlightVolumesAreKeptSeparate() {
        loadFixture();
        TransactionReport report = reports.generate();

        assertMoney("1099.99", report.failedVolume());
        assertMoney("250.00", report.inFlightVolume());
    }

    @Test
    void requestedVolumeIsEverythingAndEqualsTheThreePartsAdded() {
        loadFixture();
        TransactionReport report = reports.generate();

        assertMoney("27100.49", report.requestedVolume());
        BigDecimal parts = report.completedVolume().add(report.failedVolume()).add(report.inFlightVolume());
        assertEquals(0, report.requestedVolume().compareTo(parts));
    }

    @Test
    void failureRateIsFailedOverFinishedNotOverEverything() {
        loadFixture();
        // 2 failed of 5 finished = 40.0 (the ROUTED and PENDING rows have no outcome yet)
        assertEquals("40.0", reports.generate().failureRatePercent().toPlainString());
    }

    @Test
    void failureRateIsZeroWhenNothingHasFinishedYet() {
        addPending("p1", "50.00", T0);
        addRouted("r1", "200.00", T0.plusSeconds(1));
        assertEquals("0.0", reports.generate().failureRatePercent().toPlainString());
    }

    @Test
    void completedPaymentsAreGroupedByProvider() {
        loadFixture();
        TransactionReport report = reports.generate();

        assertEquals(List.of("PROVIDER_A", "PROVIDER_B"), List.copyOf(report.completedByProvider().keySet()));
        assertEquals(2, report.completedByProvider().get("PROVIDER_A").completedCount());
        assertMoney("750.50", report.completedByProvider().get("PROVIDER_A").completedVolume());
        assertEquals(1, report.completedByProvider().get("PROVIDER_B").completedCount());
        assertMoney("25000.00", report.completedByProvider().get("PROVIDER_B").completedVolume());
    }

    // ---- time window ------------------------------------------------------------

    @Test
    void aWindowIncludesTheStartAndExcludesTheEnd() {
        addCompleted("early", "100.00", "PROVIDER_A", T0);
        addCompleted("on-start", "200.00", "PROVIDER_A", T0.plusSeconds(3600));
        addCompleted("inside", "300.00", "PROVIDER_A", T0.plusSeconds(5400));
        addCompleted("on-end", "400.00", "PROVIDER_A", T0.plusSeconds(7200));

        TransactionReport report = reports.generate(T0.plusSeconds(3600), T0.plusSeconds(7200));

        assertEquals(2, report.totalAttempts());
        assertMoney("500.00", report.completedVolume());
    }

    @Test
    void aWindowMustStartBeforeItEnds() {
        assertThrows(IllegalArgumentException.class, () -> reports.generate(T0, T0));
        assertThrows(IllegalArgumentException.class, () -> reports.generate(T0.plusSeconds(1), T0));
    }

    // ---- the report itself ------------------------------------------------------

    @Test
    void theReportIsASnapshotThatCannotBeChangedAfterwards() {
        loadFixture();
        TransactionReport report = reports.generate();
        assertThrows(UnsupportedOperationException.class,
                () -> report.countByStatus().put(TransactionStatus.FAILED, 99));
        assertThrows(UnsupportedOperationException.class,
                () -> report.completedByProvider().clear());
    }

    @Test
    void theStandUpTextStatesTheNumbers() {
        loadFixture();
        String text = reports.generate().toStandUpText();

        assertTrue(text.contains("Attempts received: 7"));
        assertTrue(text.contains("PENDING 1, ROUTED 1, COMPLETED 3, FAILED 2"));
        assertTrue(text.contains("Failed: 2 (40.0%)"));
        assertTrue(text.contains("Paid out (COMPLETED only): R25750.50"));
        assertTrue(text.contains("Failed volume: R1099.99"));
        assertTrue(text.contains("PROVIDER_A: 2 payment(s), R750.50"));
    }

    // ---- reports built from what the pipeline really saved ---------------------

    @Test
    void theReportOnlyCountsRowsThePipelineSavedAndNeverReplays() {
        RoutingConfig config = new RoutingConfig();
        ReliableTransactionPipeline pipeline = new ReliableTransactionPipeline(
                new DefaultRoutingEngine(StandardRules.create(config),
                        List.of(new ProviderA(), new ProviderB()), config),
                new BasicRiskEvaluator(config, new InMemoryTransactionHistory()),
                store, PipelinePolicy.standard(), Clock.fixed(T0, ZoneOffset.UTC), line -> { });

        pipeline.process("a", new Transaction(new BigDecimal("300.00"), "FNB", T0));
        pipeline.process("b", new Transaction(new BigDecimal("300.00"), "TYME", T0));
        pipeline.process("a", new Transaction(new BigDecimal("300.00"), "FNB", T0));   // replay

        TransactionReport report = reports.generate();
        assertEquals(2, report.totalAttempts());
        assertEquals(1, report.count(TransactionStatus.COMPLETED));
        assertEquals(1, report.count(TransactionStatus.FAILED));
        assertMoney("300.00", report.completedVolume());
        assertMoney("300.00", report.failedVolume());
    }
}
