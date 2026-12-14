package com.paynestsystem.persistence;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.reliability.TransactionRecord;
import com.paynestsystem.reliability.TransactionStatus;
import com.paynestsystem.risk.RiskLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The rulebook EVERY store must pass. The in-memory store runs it now; the H2 store
 * will extend this same class in the next step, so both are held to the same rules.
 */
abstract class TransactionRecordStoreContract {

    static final Instant T0 = Instant.parse("2026-12-09T08:00:00Z");

    TransactionRecordStore store;

    /** Each test gets a brand-new, empty store. */
    abstract TransactionRecordStore newStore();

    @BeforeEach
    void setUpStore() {
        store = newStore();
    }

    static TransactionRecord pending(String key, Instant at) {
        Transaction tx = new Transaction(new BigDecimal("300.00"), "FNB", at);
        return TransactionRecord.pending(key, tx, at);
    }

    @Test
    void savedRecordCanBeFoundById() {
        TransactionRecord r = pending("key-1", T0);
        store.save(r);
        TransactionRecord found = store.findById(r.getId()).orElseThrow();
        assertEquals("key-1", found.getIdempotencyKey());
        assertEquals(TransactionStatus.PENDING, found.getStatus());
        assertEquals(new BigDecimal("300.00"), found.getTransaction().getAmount());
        assertEquals("FNB", found.getTransaction().getBank());
        assertEquals(T0, found.getCreatedAt());
    }

    @Test
    void savedRecordCanBeFoundByIdempotencyKey() {
        TransactionRecord r = pending("key-1", T0);
        store.save(r);
        assertEquals(r.getId(), store.findByIdempotencyKey("key-1").orElseThrow().getId());
    }

    @Test
    void unknownIdOrKeyGivesEmpty() {
        assertTrue(store.findById("nope").isEmpty());
        assertTrue(store.findByIdempotencyKey("nope").isEmpty());
    }

    @Test
    void secondSaveWithTheSameKeyIsRejectedAndNothingExtraIsStored() {
        store.save(pending("key-1", T0));
        assertThrows(DuplicateIdempotencyKeyException.class,
                () -> store.save(pending("key-1", T0.plusSeconds(1))));
        assertEquals(1, store.findAll().size());
    }

    @Test
    void differentKeysAreBothSaved() {
        store.save(pending("key-1", T0));
        store.save(pending("key-2", T0.plusSeconds(1)));
        assertEquals(2, store.findAll().size());
    }

    @Test
    void updateSavesStatusRoutingRiskAndFailureDetails() {
        TransactionRecord r = pending("key-1", T0);
        store.save(r);

        r.markRouted("PROVIDER_A", "Routed to PROVIDER_A", RiskLevel.MEDIUM, "medium risk", T0.plusSeconds(1));
        r.markFailed("provider down", T0.plusSeconds(2));
        store.update(r);

        TransactionRecord found = store.findById(r.getId()).orElseThrow();
        assertEquals(TransactionStatus.FAILED, found.getStatus());
        assertEquals("PROVIDER_A", found.getProviderId());
        assertEquals("Routed to PROVIDER_A", found.getRoutingSummary());
        assertEquals(RiskLevel.MEDIUM, found.getRiskLevel());
        assertEquals("medium risk", found.getRiskSummary());
        assertEquals("provider down", found.getFailureReason());
        assertEquals(T0.plusSeconds(2), found.getUpdatedAt());
        assertEquals(T0, found.getCreatedAt());
    }

    @Test
    void changesAreNotSavedUntilUpdateIsCalled() {
        TransactionRecord r = pending("key-1", T0);
        store.save(r);
        r.markFailed("changed locally only", T0.plusSeconds(1));
        assertEquals(TransactionStatus.PENDING, store.findById(r.getId()).orElseThrow().getStatus());
    }

    @Test
    void whatYouGetBackIsASnapshotNotTheStoredObject() {
        TransactionRecord r = pending("key-1", T0);
        store.save(r);
        TransactionRecord a = store.findById(r.getId()).orElseThrow();
        TransactionRecord b = store.findById(r.getId()).orElseThrow();
        assertNotSame(a, b);
        a.markFailed("local change", T0.plusSeconds(1));
        assertEquals(TransactionStatus.PENDING, store.findById(r.getId()).orElseThrow().getStatus());
    }

    @Test
    void updatingARecordThatWasNeverSavedIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> store.update(pending("key-1", T0)));
    }

        @Test
    void amountsFinerThanACentAreNotStored() {
        Transaction tx = new Transaction(new BigDecimal("10.005"), "FNB", T0);
        assertThrows(IllegalArgumentException.class,
                () -> store.save(TransactionRecord.pending("key-1", tx, T0)));
        assertTrue(store.findAll().isEmpty());
    }

    @Test
    void findAllReturnsEveryRecordOldestFirst() {
        TransactionRecord later = pending("key-later", T0.plusSeconds(60));
        TransactionRecord earlier = pending("key-earlier", T0);
        store.save(later);
        store.save(earlier);
        List<TransactionRecord> all = store.findAll();
        assertEquals(List.of("key-earlier", "key-later"),
                all.stream().map(TransactionRecord::getIdempotencyKey).toList());
    }

    @Test
void staleCopyCannotOverwriteAFinalStatus() {
    TransactionRecord r = pending("key-1", T0);
    store.save(r);
    r.markRouted("PROVIDER_A", "Routed to PROVIDER_A", RiskLevel.LOW, "low risk", T0.plusSeconds(1));
    store.update(r);

    TransactionRecord first = store.findById(r.getId()).orElseThrow();
    TransactionRecord stale = store.findById(r.getId()).orElseThrow();
    first.markFailed("declined", T0.plusSeconds(2));
    store.update(first);
    stale.markCompleted(T0.plusSeconds(3));

    assertThrows(IllegalStateException.class, () -> store.update(stale));
    TransactionRecord saved = store.findById(r.getId()).orElseThrow();
    assertEquals(TransactionStatus.FAILED, saved.getStatus());
    assertEquals("declined", saved.getFailureReason());
    }
}
