package com.paynestsystem.reporting;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.persistence.jdbc.H2TransactionRecordStore;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.reliability.PipelinePolicy;
import com.paynestsystem.reliability.ReliableTransactionPipeline;
import com.paynestsystem.reliability.TransactionStatus;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.rules.StandardRules;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Report numbers read back from a real H2 file after a "restart". Every test gets a
 * fresh database file, so reruns never depend on what an earlier run left behind.
 */
class ReportWithH2Test {

    private static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");

    @TempDir
    Path tempDir;

    private String url;

    TransactionRecordStore openStore() {
        url = H2TransactionRecordStore.fileUrl(tempDir.resolve("paynest"));
        return new H2TransactionRecordStore(url);
    }

    /** Opens the SAME database file again, as a restarted app would. */
    TransactionRecordStore reopenStore() {
        return new H2TransactionRecordStore(url);
    }

    private ReliableTransactionPipeline pipeline(TransactionRecordStore store) {
        RoutingConfig config = new RoutingConfig();
        return new ReliableTransactionPipeline(
                new DefaultRoutingEngine(StandardRules.create(config),
                        List.of(new ProviderA(), new ProviderB()), config),
                new BasicRiskEvaluator(config, new InMemoryTransactionHistory()),
                store, PipelinePolicy.standard(), Clock.fixed(T0, ZoneOffset.UTC), line -> { });
    }

    private static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, T0);
    }

    @Test
    void theReportMatchesWhatThePipelineSavedEvenAfterARestart() {
        ReliableTransactionPipeline first = pipeline(openStore());
        first.process("k1", tx("300.00", "FNB"));        // COMPLETED via PROVIDER_A
        first.process("k2", tx("25000.00", "FNB"));      // COMPLETED via PROVIDER_B
        first.process("k3", tx("300.00", "TYME"));       // FAILED: unsupported bank
        first.process("k1", tx("300.00", "FNB"));        // replay: no new row

        TransactionRecordStore afterRestart = reopenStore();
        TransactionReport report = new ReportGenerator(afterRestart).generate();

        assertEquals(3, report.totalAttempts());
        assertEquals(2, report.count(TransactionStatus.COMPLETED));
        assertEquals(1, report.count(TransactionStatus.FAILED));
        assertEquals(0, new BigDecimal("25300.00").compareTo(report.completedVolume()));
        assertEquals(0, new BigDecimal("300.00").compareTo(report.failedVolume()));
        assertEquals("33.3", report.failureRatePercent().toPlainString());
    }

    @Test
    void aFreshDatabaseFileGivesAnEmptyReport() {
        TransactionReport report = new ReportGenerator(openStore()).generate();
        assertEquals(0, report.totalAttempts());
        assertEquals(0, new BigDecimal("0.00").compareTo(report.completedVolume()));
    }
}
