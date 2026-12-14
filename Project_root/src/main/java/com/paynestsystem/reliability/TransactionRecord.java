package com.paynestsystem.reliability;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskLevel;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * The saved row for one payment attempt: who/what it was (id, idempotency key,
 * transaction details), where it is in its life (status) and what support needs
 * to explain it later (routing summary, risk, failure reason).
 *
 * The status can only change through the methods below, and every change is
 * checked against TransactionStatus.canMoveTo, so an illegal jump is rejected.
 */
public class TransactionRecord {

    private final String id;
    private final String idempotencyKey;
    private final Transaction transaction;
    private final Instant createdAt;

    private TransactionStatus status;
    private String providerId;
    private String routingSummary;
    private RiskLevel riskLevel;
    private String riskSummary;
    private String failureReason;
    private Instant updatedAt;

    /** Start a brand-new attempt: PENDING, with a fresh unique id. */
    public static TransactionRecord pending(String idempotencyKey, Transaction transaction, Instant now) {
        return new TransactionRecord(UUID.randomUUID().toString(), idempotencyKey, transaction,
                TransactionStatus.PENDING, null, null, null, null, null, now, now);
    }

    /** Rebuild a record that was already saved (used by the database store, never by the pipeline). */
    public static TransactionRecord restore(String id, String idempotencyKey, Transaction transaction,
                                            TransactionStatus status, String providerId,
                                            String routingSummary, RiskLevel riskLevel,
                                            String riskSummary, String failureReason,
                                            Instant createdAt, Instant updatedAt) {
        return new TransactionRecord(id, idempotencyKey, transaction, status, providerId,
                routingSummary, riskLevel, riskSummary, failureReason, createdAt, updatedAt);
    }

    private TransactionRecord(String id, String idempotencyKey, Transaction transaction,
                              TransactionStatus status, String providerId, String routingSummary,
                              RiskLevel riskLevel, String riskSummary, String failureReason,
                              Instant createdAt, Instant updatedAt) {
        this.id = requireText(id, "id");
        this.idempotencyKey = requireText(idempotencyKey, "idempotencyKey");
        this.transaction = Objects.requireNonNull(transaction, "transaction is required");
        this.status = Objects.requireNonNull(status, "status is required");
        this.providerId = providerId;
        this.routingSummary = routingSummary;
        this.riskLevel = riskLevel;
        this.riskSummary = riskSummary;
        this.failureReason = failureReason;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
    }

    /** PENDING -> ROUTED: routing and risk are done and a provider was chosen. */
    public void markRouted(String providerId, String routingSummary,
                           RiskLevel riskLevel, String riskSummary, Instant now) {
        moveTo(TransactionStatus.ROUTED, now);
        this.providerId = requireText(providerId, "providerId");
        this.routingSummary = routingSummary;
        this.riskLevel = Objects.requireNonNull(riskLevel, "riskLevel is required");
        this.riskSummary = riskSummary;
    }

    /** ROUTED -> COMPLETED: the provider accepted the payment. */
    public void markCompleted(Instant now) {
        moveTo(TransactionStatus.COMPLETED, now);
    }

    /**
     * PENDING or ROUTED -> FAILED. A reason is mandatory so every FAILED row
     * can be explained in support. Routing and risk details may be attached
     * if they were already known (for example a risk rejection after routing).
     */
    public void markFailed(String reason, Instant now) {
        requireText(reason, "reason");
        moveTo(TransactionStatus.FAILED, now);
        this.failureReason = reason;
    }

    /** Attach what routing/risk decided even though the attempt then failed (support needs it). */
    public void attachDecisionDetails(String providerId, String routingSummary,
                                      RiskLevel riskLevel, String riskSummary) {
        this.providerId = providerId;
        this.routingSummary = routingSummary;
        this.riskLevel = riskLevel;
        this.riskSummary = riskSummary;
    }

    private void moveTo(TransactionStatus next, Instant now) {
        Objects.requireNonNull(now, "now is required");
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException(
                    "Illegal status change " + status + " -> " + next + " for record " + id);
        }
        this.status = next;
        this.updatedAt = now;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    public String getId() { return id; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Transaction getTransaction() { return transaction; }
    public TransactionStatus getStatus() { return status; }
    public String getProviderId() { return providerId; }
    public String getRoutingSummary() { return routingSummary; }
    public RiskLevel getRiskLevel() { return riskLevel; }
    public String getRiskSummary() { return riskSummary; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
