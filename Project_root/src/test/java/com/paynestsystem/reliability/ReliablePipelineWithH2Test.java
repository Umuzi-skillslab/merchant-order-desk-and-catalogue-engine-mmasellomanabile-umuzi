package com.paynestsystem.reliability;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.persistence.jdbc.H2TransactionRecordStore;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.rules.StandardRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The whole chain for real: your Capstone 3/4 routing engine and risk evaluator, the
 * pipeline, and an H2 database file. Each test gets a fresh file in a temp folder.
 */
class ReliablePipelineWithH2Test {

    private static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");

    @TempDir
    Path tempDir;

    private String url;
    private final List<String> logLines = new ArrayList<>();

    TransactionRecordStore openStore() {
        url = H2TransactionRecordStore.fileUrl(tempDir.resolve("paynest"));
        return new H2TransactionRecordStore(url);
    }

    /** Opens the SAME database file again, as a restarted app would. */
    TransactionRecordStore reopenStore() {
        return new H2TransactionRecordStore(url);
    }

    private ReliableTransactionPipeline pipeline(TransactionRecordStore store, ProviderA a, ProviderB b) {
        RoutingConfig config = new RoutingConfig();
        DefaultRoutingEngine engine =
                new DefaultRoutingEngine(StandardRules.create(config), List.of(a, b), config);
        BasicRiskEvaluator risk = new BasicRiskEvaluator(config, new InMemoryTransactionHistory());
        return new ReliableTransactionPipeline(engine, risk, store, PipelinePolicy.standard(),
                Clock.fixed(T0, ZoneOffset.UTC), logLines::add);
    }

    private ReliableTransactionPipeline pipeline(TransactionRecordStore store) {
        return pipeline(store, new ProviderA(), new ProviderB());
    }

    private static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, T0);
    }

    @Test
    void aSmallFnbPaymentIsRoutedToProviderAPaidAndSaved() {
        TransactionRecordStore store = openStore();
        PipelineResult result = pipeline(store).process("order-1001", tx("300.00", "FNB"));

        assertEquals(TransactionStatus.COMPLETED, result.status());
        TransactionRecord saved = store.findByIdempotencyKey("order-1001").orElseThrow();
        assertEquals(TransactionStatus.COMPLETED, saved.getStatus());
        assertEquals("PROVIDER_A", saved.getProviderId());
        assertEquals(RiskLevel.LOW, saved.getRiskLevel());
        assertTrue(saved.getRoutingSummary().contains("PROVIDER_A"));
    }

    @Test
    void aLargePaymentGoesToProviderBAndKeepsItsHighRiskLevel() {
        TransactionRecordStore store = openStore();
        PipelineResult result = pipeline(store).process("order-1002", tx("25000.00", "FNB"));

        assertEquals(TransactionStatus.COMPLETED, result.status());
        assertEquals("PROVIDER_B", result.record().getProviderId());
        assertEquals(RiskLevel.HIGH, result.record().getRiskLevel());
    }

    @Test
    void anUnsupportedBankIsSavedAsFailedWithTheRoutingReason() {
        TransactionRecordStore store = openStore();
        PipelineResult result = pipeline(store).process("order-1003", tx("300.00", "TYME"));

        assertEquals(TransactionStatus.FAILED, result.status());
        TransactionRecord saved = store.findByIdempotencyKey("order-1003").orElseThrow();
        assertEquals(TransactionStatus.FAILED, saved.getStatus());
        assertTrue(saved.getFailureReason().contains("not supported"));
        assertNull(saved.getProviderId());
    }

    @Test
    void whenEveryProviderIsDownTheAttemptIsSavedAsFailedAndExplained() {
        ProviderA a = new ProviderA();
        ProviderB b = new ProviderB();
        a.setAvailable(false);
        b.setAvailable(false);
        TransactionRecordStore store = openStore();

        PipelineResult result = pipeline(store, a, b).process("order-1004", tx("300.00", "FNB"));

        assertEquals(TransactionStatus.FAILED, result.status());
        assertTrue(store.findByIdempotencyKey("order-1004").orElseThrow()
                .getFailureReason().contains("unavailable"));
    }

    @Test
    void theSameKeyAfterARestartReplaysTheSavedOutcome() {
        PipelineResult first = pipeline(openStore()).process("order-1005", tx("300.00", "FNB"));

        // "restart": a brand-new store object and pipeline on the same database file
        TransactionRecordStore afterRestart = reopenStore();
        PipelineResult replay = pipeline(afterRestart).process("order-1005", tx("300.00", "FNB"));

        assertTrue(replay.duplicate());
        assertEquals(first.record().getId(), replay.record().getId());
        assertEquals(TransactionStatus.COMPLETED, replay.status());
        assertEquals(1, afterRestart.findAll().size());
    }

    @Test
    void aFreshDatabaseStartsEmptyAndOnlyHoldsWhatThePipelineSaved() {
        TransactionRecordStore store = openStore();
        assertEquals(0, store.findAll().size());

        ReliableTransactionPipeline p = pipeline(store);
        p.process("a", tx("300.00", "FNB"));
        p.process("b", tx("300.00", "TYME"));
        p.process("a", tx("300.00", "FNB"));   // duplicate: no new row

        assertEquals(2, store.findAll().size());
    }
}
