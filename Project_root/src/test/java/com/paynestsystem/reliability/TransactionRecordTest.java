package com.paynestsystem.reliability;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskLevel;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** A record starts PENDING and can only change status along the allowed path. */
class TransactionRecordTest {

    private static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");
    private static final Instant T1 = T0.plusSeconds(5);
    private static final Instant T2 = T0.plusSeconds(10);

    private static Transaction tx() {
        return new Transaction(new BigDecimal("300.00"), "FNB", T0);
    }

    private static TransactionRecord pending() {
        return TransactionRecord.pending("key-1", tx(), T0);
    }

    @Test
    void newRecordIsPendingWithIdKeyAndTimes() {
        TransactionRecord r = pending();
        assertEquals(TransactionStatus.PENDING, r.getStatus());
        assertNotNull(r.getId());
        assertEquals("key-1", r.getIdempotencyKey());
        assertEquals(T0, r.getCreatedAt());
        assertEquals(T0, r.getUpdatedAt());
        assertNull(r.getFailureReason());
    }

    @Test
    void everyNewRecordGetsItsOwnId() {
        assertNotEquals(pending().getId(), pending().getId());
    }

    @Test
    void happyPathPendingRoutedCompleted() {
        TransactionRecord r = pending();
        r.markRouted("PROVIDER_A", "Routed to PROVIDER_A", RiskLevel.LOW, "low risk", T1);
        assertEquals(TransactionStatus.ROUTED, r.getStatus());
        assertEquals("PROVIDER_A", r.getProviderId());
        assertEquals(RiskLevel.LOW, r.getRiskLevel());
        assertEquals(T1, r.getUpdatedAt());

        r.markCompleted(T2);
        assertEquals(TransactionStatus.COMPLETED, r.getStatus());
        assertEquals(T2, r.getUpdatedAt());
        assertEquals(T0, r.getCreatedAt());
    }

    @Test
    void failureFromPendingKeepsTheReason() {
        TransactionRecord r = pending();
        r.markFailed("unsupported bank", T1);
        assertEquals(TransactionStatus.FAILED, r.getStatus());
        assertEquals("unsupported bank", r.getFailureReason());
    }

    @Test
    void failureAfterRoutingKeepsRoutingDetailsForSupport() {
        TransactionRecord r = pending();
        r.markRouted("PROVIDER_A", "Routed to PROVIDER_A", RiskLevel.LOW, "low risk", T1);
        r.markFailed("provider down", T2);
        assertEquals(TransactionStatus.FAILED, r.getStatus());
        assertEquals("PROVIDER_A", r.getProviderId());
        assertEquals("provider down", r.getFailureReason());
    }

    @Test
    void cannotCompleteStraightFromPending() {
        TransactionRecord r = pending();
        assertThrows(IllegalStateException.class, () -> r.markCompleted(T1));
        assertEquals(TransactionStatus.PENDING, r.getStatus());
    }

    @Test
    void failedRowCanNeverBecomeCompletedOrRouted() {
        TransactionRecord r = pending();
        r.markFailed("boom", T1);
        assertThrows(IllegalStateException.class, () -> r.markCompleted(T2));
        assertThrows(IllegalStateException.class,
                () -> r.markRouted("PROVIDER_A", "x", RiskLevel.LOW, "x", T2));
        assertEquals(TransactionStatus.FAILED, r.getStatus());
    }

    @Test
    void completedRowCannotBeFailedLater() {
        TransactionRecord r = pending();
        r.markRouted("PROVIDER_A", "x", RiskLevel.LOW, "x", T1);
        r.markCompleted(T2);
        assertThrows(IllegalStateException.class, () -> r.markFailed("late", T2.plusSeconds(1)));
        assertEquals(TransactionStatus.COMPLETED, r.getStatus());
    }

    @Test
    void failureNeedsAReason() {
        assertThrows(IllegalArgumentException.class, () -> pending().markFailed(" ", T1));
        assertThrows(IllegalArgumentException.class, () -> pending().markFailed(null, T1));
    }

    @Test
    void blankIdempotencyKeyIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> TransactionRecord.pending(" ", tx(), T0));
        assertThrows(IllegalArgumentException.class, () -> TransactionRecord.pending(null, tx(), T0));
    }

    @Test
    void transactionIsRequired() {
        assertThrows(NullPointerException.class, () -> TransactionRecord.pending("k", null, T0));
    }

    @Test
    void restoreRebuildsASavedRecordExactly() {
        Transaction t = tx();
        TransactionRecord r = TransactionRecord.restore("id-1", "key-1", t, TransactionStatus.FAILED,
                "PROVIDER_A", "routed", RiskLevel.HIGH, "high", "declined", T0, T1);
        assertEquals("id-1", r.getId());
        assertEquals(TransactionStatus.FAILED, r.getStatus());
        assertSame(t, r.getTransaction());
        assertEquals("declined", r.getFailureReason());
        assertEquals(T1, r.getUpdatedAt());
    }
}
