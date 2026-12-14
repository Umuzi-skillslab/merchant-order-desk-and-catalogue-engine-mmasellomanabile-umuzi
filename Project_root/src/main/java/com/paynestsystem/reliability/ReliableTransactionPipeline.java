package com.paynestsystem.reliability;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.DuplicateIdempotencyKeyException;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.providers.PaymentProvider;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskEvaluator;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.routing.RouteDecision;
import com.paynestsystem.routing.RoutingEngine;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Handles one payment attempt from start to finish and saves every step.
 *
 * IDEMPOTENCY (at-least-once in, exactly-once effect out)
 *  Callers may send the same request many times (retries, duplicate webhooks). The
 *  idempotency key is the client reference. The FIRST arrival creates a row; every
 *  later arrival with that key replays the saved row and does nothing else: no routing,
 *  no risk scoring, no provider call. The UNIQUE key in the store is the final guard, so
 *  even two requests at the same instant cannot both be posted.
 *
 * ORDER OF WORK (each arrow is saved to the store)
 *  save PENDING -> route -> assess risk -> save ROUTED -> call provider -> save COMPLETED or FAILED
 *  The row is saved as ROUTED BEFORE the provider is called, so a crash during the call
 *  leaves an honest "ROUTED, outcome unknown" row and never a missing one.
 *
 * FAILURE POLICY (simplified, terminal)
 *  Any problem while processing (routing error, risk error, no provider, provider declined,
 *  provider down, provider crash, rejected by policy) ends the attempt as FAILED with a
 *  readable reason. FAILED is final: replaying the same key returns the same FAILED row.
 *  To really try again, the caller sends a NEW idempotency key.
 *
 * STORE FAILURES
 *  If the store itself breaks, a PersistenceException is thrown to the caller. Nothing is
 *  ever reported as COMPLETED unless the COMPLETED status was saved.
 */
public class ReliableTransactionPipeline {

    private static final int MAX_LOG_TEXT = 200;

    private final RoutingEngine routingEngine;
    private final RiskEvaluator riskEvaluator;
    private final TransactionRecordStore store;
    private final PipelinePolicy policy;
    private final Clock clock;
    private final Consumer<String> supportLog;

    public ReliableTransactionPipeline(RoutingEngine routingEngine,
                                       RiskEvaluator riskEvaluator,
                                       TransactionRecordStore store,
                                       PipelinePolicy policy,
                                       Clock clock,
                                       Consumer<String> supportLog) {
        this.routingEngine = Objects.requireNonNull(routingEngine, "routingEngine is required");
        this.riskEvaluator = Objects.requireNonNull(riskEvaluator, "riskEvaluator is required");
        this.store = Objects.requireNonNull(store, "store is required");
        this.policy = Objects.requireNonNull(policy, "policy is required");
        this.clock = Objects.requireNonNull(clock, "clock is required");
        this.supportLog = Objects.requireNonNull(supportLog, "supportLog is required");
    }

    public PipelineResult process(String idempotencyKey, Transaction transaction) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("idempotencyKey must not be blank");
        }
        Objects.requireNonNull(transaction, "transaction is required");

               String key = idempotencyKey.strip();

        // 1. Seen before? Replay the saved outcome and stop.
        TransactionRecord existing = store.findByIdempotencyKey(key).orElse(null);
        if (existing != null) {
            return replay(existing, transaction);
        }

        // 2. First arrival: save PENDING. If someone else saved the same key a moment ago,
        //    the store refuses and we replay their row instead.
        TransactionRecord record = TransactionRecord.pending(key, transaction, now());
        try {
            store.save(record);
        } catch (DuplicateIdempotencyKeyException lostTheRace) {
            TransactionRecord winner = store.findByIdempotencyKey(key)
                    .orElseThrow(() -> new IllegalStateException(
                            "Key reported as duplicate but no record found: " + key));
            return replay(winner, transaction);
        }
        log("RECEIVED", record, null);

        // 3. Do the work. Every outcome is saved before this method returns.
        run(record, transaction);
        return new PipelineResult(record, false);
    }

    private void run(TransactionRecord record, Transaction transaction) {
        RouteDecision decision;
        try {
            decision = routingEngine.route(transaction);
        } catch (RuntimeException e) {
            fail(record, "Routing error: " + describe(e));
            return;
        }

        RiskAssessment risk;
        try {
            risk = riskEvaluator.assess(transaction);
        } catch (RuntimeException e) {
            fail(record, "Risk evaluation error: " + describe(e));
            return;
        }

        PaymentProvider provider = decision.getSelectedProvider();
        String routingSummary = decision.getReason() + " | rules=" + decision.getAppliedRules();

        if (provider == null) {
            record.attachDecisionDetails(null, routingSummary, risk.level(), risk.reason());
            fail(record, decision.getReason());
            return;
        }
        if (policy.rejectHighRisk() && risk.level() == RiskLevel.HIGH) {
            record.attachDecisionDetails(provider.getId(), routingSummary, risk.level(), risk.reason());
            fail(record, "Rejected by risk policy: risk level HIGH");
            return;
        }

        // Save ROUTED before touching the provider (see class comment).
        record.markRouted(provider.getId(), routingSummary, risk.level(), risk.reason(), now());
        store.update(record);
        log("ROUTED", record, null);

        if (!policy.executeProvider()) {
            return;
        }

        boolean accepted;
        try {
            accepted = provider.process(transaction);
        } catch (RuntimeException e) {
            fail(record, "Provider " + provider.getId() + " error: " + describe(e));
            return;
        }

        if (accepted) {
            record.markCompleted(now());
            store.update(record);
            log("COMPLETED", record, null);
        } else {
            fail(record, "Provider " + provider.getId() + " declined the payment");
        }
    }

    private void fail(TransactionRecord record, String reason) {
        record.markFailed(reason, now());
        store.update(record);
        log("FAILED", record, reason);
    }

    private PipelineResult replay(TransactionRecord existing, Transaction transaction) {
        boolean sameAmount = existing.getTransaction().getAmount().compareTo(transaction.getAmount()) == 0;
        boolean sameBank = existing.getTransaction().getBank().equals(transaction.getBank());
        if (!sameAmount || !sameBank) {
            log("CONFLICT", existing, "same key, different payment");
            throw new IdempotencyConflictException(existing.getIdempotencyKey());
        }
        log("DUPLICATE", existing, null);
        return new PipelineResult(existing, true);
    }

    private Instant now() {
        return clock.instant();
    }

    private static String describe(RuntimeException e) {
        return e.getClass().getSimpleName() + ": " + e.getMessage();
    }

    /** One line per step, stable fields, control characters and quotes removed. */
    private void log(String event, TransactionRecord record, String reason) {
        StringBuilder line = new StringBuilder("PIPELINE event=").append(event)
                .append(" key=\"").append(safe(record.getIdempotencyKey())).append('"')
                .append(" id=").append(record.getId())
                .append(" status=").append(record.getStatus())
                .append(" provider=").append(record.getProviderId() == null ? "NONE" : record.getProviderId())
                .append(" risk=").append(record.getRiskLevel() == null ? "N/A" : record.getRiskLevel());
        if (reason != null) {
            line.append(" reason=\"").append(safe(reason)).append('"');
        }
        supportLog.accept(line.toString());
    }

    private static String safe(String text) {
        String cleaned = text.replaceAll("\\p{Cntrl}", "_").replace('"', '\'');
        return cleaned.length() <= MAX_LOG_TEXT ? cleaned : cleaned.substring(0, MAX_LOG_TEXT - 3) + "...";
    }
}
