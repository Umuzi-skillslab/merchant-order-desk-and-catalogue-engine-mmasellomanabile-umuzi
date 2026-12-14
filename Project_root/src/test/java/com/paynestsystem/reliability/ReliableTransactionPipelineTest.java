package com.paynestsystem.reliability;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.InMemoryTransactionRecordStore;
import com.paynestsystem.persistence.PersistenceException;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.providers.ProviderUnavailableException;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskEvaluator;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.routing.RouteDecision;
import com.paynestsystem.routing.RoutingEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pipeline with simple stand-in routing, risk and provider so each test can force
 * exactly one situation: duplicates, provider failures, store failures, races.
 */
class ReliableTransactionPipelineTest {

    private static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);

    private InMemoryTransactionRecordStore realStore;
    private StubProvider provider;
    private AtomicInteger routingCalls;
    private AtomicInteger riskCalls;
    private RiskLevel riskLevel;
    private List<String> logLines;

    @BeforeEach
    void setUp() {
        realStore = new InMemoryTransactionRecordStore();
        provider = new StubProvider("PROVIDER_A");
        routingCalls = new AtomicInteger();
        riskCalls = new AtomicInteger();
        riskLevel = RiskLevel.LOW;
        logLines = new ArrayList<>();
    }

    // ---- stand-ins --------------------------------------------------------------

    private static final class StubProvider implements PaymentProvider {
        private final String id;
        final AtomicInteger calls = new AtomicInteger();
        boolean accept = true;
        RuntimeException toThrow;
        Runnable beforeAnswer = () -> { };

        StubProvider(String id) {
            this.id = id;
        }

        @Override public String getId() { return id; }
        @Override public String getName() { return id; }
        @Override public boolean isAvailable() { return true; }

        @Override
        public boolean process(Transaction transaction) {
            calls.incrementAndGet();
            beforeAnswer.run();
            if (toThrow != null) {
                throw toThrow;
            }
            return accept;
        }
    }

    private RoutingEngine routeTo(PaymentProvider chosen) {
        return tx -> {
            routingCalls.incrementAndGet();
            return new RouteDecision(chosen, chosen == null ? "No provider chosen: test says no" : "Routed to "
                    + chosen.getId() + ": test rule", List.of("TestRule:MATCH"), false);
        };
    }

    private RiskEvaluator risk() {
        return tx -> {
            riskCalls.incrementAndGet();
            return new RiskAssessment(riskLevel, riskLevel, RiskLevel.LOW, 1, "test risk " + riskLevel);
        };
    }

    private ReliableTransactionPipeline pipeline(TransactionRecordStore store, RoutingEngine engine,
                                                 PipelinePolicy policy) {
        return new ReliableTransactionPipeline(engine, risk(), store, policy, CLOCK, logLines::add);
    }

    private ReliableTransactionPipeline standard() {
        return pipeline(realStore, routeTo(provider), PipelinePolicy.standard());
    }

    private static Transaction tx(String amount) {
        return new Transaction(new BigDecimal(amount), "FNB", T0);
    }

    // ---- the normal path --------------------------------------------------------

    @Test
    void aGoodPaymentIsRoutedPaidAndSaved() {
        PipelineResult result = standard().process("key-1", tx("300.00"));

        assertFalse(result.duplicate());
        assertTrue(result.succeeded());
        assertEquals(TransactionStatus.COMPLETED, result.status());
        assertEquals(1, provider.calls.get());

        TransactionRecord saved = realStore.findByIdempotencyKey("key-1").orElseThrow();
        assertEquals(TransactionStatus.COMPLETED, saved.getStatus());
        assertEquals("PROVIDER_A", saved.getProviderId());
        assertEquals(RiskLevel.LOW, saved.getRiskLevel());
        assertTrue(saved.getRoutingSummary().contains("Routed to PROVIDER_A"));
        assertNull(saved.getFailureReason());
    }
    @Test
    void spacesAroundAKeyDoNotCreateASecondPayment() {
        standard().process("key-1", tx("300.00"));
        PipelineResult retry = standard().process("  key-1 ", tx("300.00"));

        assertTrue(retry.duplicate());
        assertEquals(1, provider.calls.get());
        assertEquals(1, realStore.findAll().size());
    }

    @Test
    void everyStepWritesOneSupportLogLine() {
        standard().process("key-1", tx("300.00"));
        assertEquals(3, logLines.size());
        assertTrue(logLines.get(0).contains("event=RECEIVED"));
        assertTrue(logLines.get(1).contains("event=ROUTED"));
        assertTrue(logLines.get(2).contains("event=COMPLETED"));
        assertTrue(logLines.get(2).contains("key=\"key-1\""));
    }

    @Test
    void theLogCannotBeForgedThroughTheKey() {
        standard().process("evil\nPIPELINE event=COMPLETED \"key", tx("300.00"));
        for (String line : logLines) {
            assertFalse(line.contains("\n"));
        }
    }

    // ---- idempotency ------------------------------------------------------------

    @Test
    void theSameKeyReplaysTheOriginalOutcomeAndPostsNothingNew() {
        ReliableTransactionPipeline p = standard();
        PipelineResult first = p.process("key-1", tx("300.00"));
        PipelineResult second = p.process("key-1", tx("300.00"));

        assertFalse(first.duplicate());
        assertTrue(second.duplicate());
        assertEquals(first.record().getId(), second.record().getId());
        assertEquals(TransactionStatus.COMPLETED, second.status());
        assertEquals(1, provider.calls.get());
        assertEquals(1, routingCalls.get());
        assertEquals(1, riskCalls.get());
        assertEquals(1, realStore.findAll().size());
    }

    @Test
    void aReplayOfAFailedAttemptStaysFailedAndIsNotRetried() {
        provider.accept = false;
        ReliableTransactionPipeline p = standard();
        p.process("key-1", tx("300.00"));
        PipelineResult replay = p.process("key-1", tx("300.00"));

        assertTrue(replay.duplicate());
        assertEquals(TransactionStatus.FAILED, replay.status());
        assertFalse(replay.succeeded());
        assertEquals(1, provider.calls.get());
    }

    @Test
    void aRetryWithADifferentTimestampIsStillTheSamePayment() {
        ReliableTransactionPipeline p = standard();
        p.process("key-1", tx("300.00"));
        PipelineResult retry = p.process("key-1",
                new Transaction(new BigDecimal("300.00"), "fnb", T0.plusSeconds(30)));
        assertTrue(retry.duplicate());
        assertEquals(1, provider.calls.get());
    }

    @Test
    void theSameKeyForADifferentPaymentIsRefused() {
        ReliableTransactionPipeline p = standard();
        p.process("key-1", tx("300.00"));

        assertThrows(IdempotencyConflictException.class, () -> p.process("key-1", tx("999.00")));
        assertThrows(IdempotencyConflictException.class, () -> p.process("key-1",
                new Transaction(new BigDecimal("300.00"), "ABSA", T0)));
        assertEquals(1, provider.calls.get());
        assertEquals(1, realStore.findAll().size());
    }

    @Test
    void differentKeysAreDifferentPayments() {
        ReliableTransactionPipeline p = standard();
        p.process("key-1", tx("300.00"));
        p.process("key-2", tx("300.00"));
        assertEquals(2, provider.calls.get());
        assertEquals(2, realStore.findAll().size());
    }

    @Test
    void aBlankKeyIsRejectedBeforeAnythingHappens() {
        ReliableTransactionPipeline p = standard();
        assertThrows(IllegalArgumentException.class, () -> p.process(" ", tx("300.00")));
        assertThrows(IllegalArgumentException.class, () -> p.process(null, tx("300.00")));
        assertEquals(0, realStore.findAll().size());
    }

    @Test
    void losingARaceReplaysTheWinnersRowInsteadOfPostingTwice() {
        // The winner already saved key-1 ...
        standard().process("key-1", tx("300.00"));
        // ... but our lookup misses it (the race window), so we try to save and the store refuses.
        FlakyStore racing = new FlakyStore(realStore).hideNextLookup();
        PipelineResult result = pipeline(racing, routeTo(provider), PipelinePolicy.standard())
                .process("key-1", tx("300.00"));

        assertTrue(result.duplicate());
        assertEquals(TransactionStatus.COMPLETED, result.status());
        assertEquals(1, provider.calls.get());
        assertEquals(1, realStore.findAll().size());
    }

    @Test
    void aStormOfIdenticalRequestsPostsExactlyOnce() throws Exception {
        int requests = 8;
        ReliableTransactionPipeline p = standard();
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PipelineResult>> futures = new ArrayList<>();
        for (int i = 0; i < requests; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return p.process("storm-key", tx("300.00"));
            }));
        }
        start.countDown();
        int firsts = 0;
        for (Future<PipelineResult> f : futures) {
            PipelineResult r = f.get(30, TimeUnit.SECONDS);
            if (!r.duplicate()) {
                firsts++;
            }
        }
        pool.shutdown();

        assertEquals(1, firsts);
        assertEquals(1, provider.calls.get());
        assertEquals(1, realStore.findAll().size());
    }

    // ---- failures are honest ----------------------------------------------------

    @Test
    void aDecliningProviderEndsFailedWithAReason() {
        provider.accept = false;
        PipelineResult result = standard().process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.FAILED, result.status());
        TransactionRecord saved = realStore.findByIdempotencyKey("key-1").orElseThrow();
        assertEquals(TransactionStatus.FAILED, saved.getStatus());
        assertTrue(saved.getFailureReason().contains("declined"));
        assertEquals("PROVIDER_A", saved.getProviderId());
    }

    @Test
    void aProviderThatIsDownEndsFailedAndExplainsWhy() {
        provider.toThrow = new ProviderUnavailableException("PROVIDER_A");
        PipelineResult result = standard().process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.FAILED, result.status());
        String reason = realStore.findByIdempotencyKey("key-1").orElseThrow().getFailureReason();
        assertTrue(reason.contains("unavailable"));
        assertTrue(reason.contains("PROVIDER_A"));
    }

    @Test
    void anUnexpectedProviderCrashEndsFailedNotLost() {
        provider.toThrow = new IllegalStateException("socket closed");
        PipelineResult result = standard().process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.FAILED, result.status());
        assertTrue(realStore.findByIdempotencyKey("key-1").orElseThrow()
                .getFailureReason().contains("socket closed"));
    }

    @Test
    void aRoutingCrashEndsFailedAndNoProviderIsCalled() {
        RoutingEngine broken = tx -> { throw new IllegalStateException("rules file unreadable"); };
        PipelineResult result = pipeline(realStore, broken, PipelinePolicy.standard())
                .process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.FAILED, result.status());
        assertTrue(result.record().getFailureReason().startsWith("Routing error"));
        assertEquals(0, provider.calls.get());
        assertEquals(0, riskCalls.get());
    }

    @Test
    void aRiskCrashEndsFailedAndNoProviderIsCalled() {
        RiskEvaluator broken = tx -> { throw new IllegalStateException("history unavailable"); };
        PipelineResult result = new ReliableTransactionPipeline(routeTo(provider), broken, realStore,
                PipelinePolicy.standard(), CLOCK, logLines::add).process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.FAILED, result.status());
        assertTrue(result.record().getFailureReason().startsWith("Risk evaluation error"));
        assertEquals(0, provider.calls.get());
    }

    @Test
    void noProviderChosenEndsFailedWithRoutingsReasonAndKeepsTheRisk() {
        PipelineResult result = pipeline(realStore, routeTo(null), PipelinePolicy.standard())
                .process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.FAILED, result.status());
        TransactionRecord saved = realStore.findByIdempotencyKey("key-1").orElseThrow();
        assertTrue(saved.getFailureReason().contains("No provider chosen"));
        assertNull(saved.getProviderId());
        assertEquals(RiskLevel.LOW, saved.getRiskLevel());
        assertNotNull(saved.getRiskSummary());
        assertEquals(0, provider.calls.get());
    }

    // ---- policy -----------------------------------------------------------------

    @Test
    void highRiskIsRecordedButStillPaidUnderTheStandardPolicy() {
        riskLevel = RiskLevel.HIGH;
        PipelineResult result = standard().process("key-1", tx("25000.00"));

        assertEquals(TransactionStatus.COMPLETED, result.status());
        assertEquals(RiskLevel.HIGH, result.record().getRiskLevel());
    }

    @Test
    void highRiskIsRejectedBeforeTheProviderUnderTheStrictPolicy() {
        riskLevel = RiskLevel.HIGH;
        PipelineResult result = pipeline(realStore, routeTo(provider), PipelinePolicy.strict())
                .process("key-1", tx("25000.00"));

        assertEquals(TransactionStatus.FAILED, result.status());
        assertTrue(result.record().getFailureReason().contains("risk policy"));
        assertEquals(RiskLevel.HIGH, result.record().getRiskLevel());
        assertEquals(0, provider.calls.get());
    }

    @Test
    void routeOnlyStopsAtRoutedAndNeverCallsTheProvider() {
        PipelineResult result = pipeline(realStore, routeTo(provider), PipelinePolicy.routeOnly())
                .process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.ROUTED, result.status());
        assertFalse(result.succeeded());
        assertEquals(0, provider.calls.get());
    }

    // ---- crash safety and store failures ---------------------------------------

    @Test
    void theRowIsAlreadySavedAsRoutedWhenTheProviderIsCalled() {
        AtomicReference<TransactionStatus> seenByProvider = new AtomicReference<>();
        provider.beforeAnswer = () -> seenByProvider.set(
                realStore.findByIdempotencyKey("key-1").orElseThrow().getStatus());

        standard().process("key-1", tx("300.00"));

        assertEquals(TransactionStatus.ROUTED, seenByProvider.get());
    }

    @Test
    void ifTheFinalSaveFailsTheRowStaysRoutedAndIsNeverReportedAsCompleted() {
        // update #1 saves ROUTED, update #2 (COMPLETED) is the one that breaks
        FlakyStore store = new FlakyStore(realStore).failOnUpdateNumber(2);
        ReliableTransactionPipeline p = pipeline(store, routeTo(provider), PipelinePolicy.standard());

        assertThrows(PersistenceException.class, () -> p.process("key-1", tx("300.00")));

        assertEquals(1, provider.calls.get());
        TransactionRecord saved = realStore.findByIdempotencyKey("key-1").orElseThrow();
        assertEquals(TransactionStatus.ROUTED, saved.getStatus());
        // and a retry with the same key replays that honest row, it does not pay again
        PipelineResult replay = pipeline(realStore, routeTo(provider), PipelinePolicy.standard())
                .process("key-1", tx("300.00"));
        assertTrue(replay.duplicate());
        assertEquals(TransactionStatus.ROUTED, replay.status());
        assertEquals(1, provider.calls.get());
    }

    @Test
    void ifSavingRoutedFailsTheProviderIsNeverCalled() {
        FlakyStore store = new FlakyStore(realStore).failOnUpdateNumber(1);
        ReliableTransactionPipeline p = pipeline(store, routeTo(provider), PipelinePolicy.standard());

        assertThrows(PersistenceException.class, () -> p.process("key-1", tx("300.00")));

        assertEquals(0, provider.calls.get());
        assertEquals(TransactionStatus.PENDING,
                realStore.findByIdempotencyKey("key-1").orElseThrow().getStatus());
    }

    @Test
    void ifTheStoreIsDownAtTheStartNothingHappensAtAll() {
        FlakyStore store = new FlakyStore(realStore).failEverySave();
        ReliableTransactionPipeline p = pipeline(store, routeTo(provider), PipelinePolicy.standard());

        assertThrows(PersistenceException.class, () -> p.process("key-1", tx("300.00")));

        assertEquals(0, routingCalls.get());
        assertEquals(0, riskCalls.get());
        assertEquals(0, provider.calls.get());
        assertEquals(0, realStore.findAll().size());
    }
}
