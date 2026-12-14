package com.paynestsystem.persistence;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.jdbc.H2TransactionRecordStore;
import com.paynestsystem.reliability.TransactionRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Runs the shared store rulebook against a REAL H2 database file, then adds the
 * database-only checks. Every test gets its own brand-new file in a temp folder,
 * which JUnit deletes afterwards, so reruns always start from a fresh database.
 */
class H2TransactionRecordStoreTest extends TransactionRecordStoreContract {

    @TempDir
    Path tempDir;

    private String url;

    @Override
    TransactionRecordStore newStore() {
        url = H2TransactionRecordStore.fileUrl(tempDir.resolve("paynest"));
        return new H2TransactionRecordStore(url);
    }

    @Test
    void savedRecordsSurviveARestart() {
        TransactionRecord r = pending("key-1", T0);
        store.save(r);

        TransactionRecordStore afterRestart = new H2TransactionRecordStore(url);

        assertEquals(r.getId(), afterRestart.findByIdempotencyKey("key-1").orElseThrow().getId());
        assertEquals(1, afterRestart.findAll().size());
    }

    @Test
    void theDatabaseItselfRefusesADuplicateKey() throws SQLException {
        store.save(pending("key-1", T0));
        String sql = "INSERT INTO transaction_record (id, idempotency_key, amount, bank, transaction_time, "
                + "status, created_at, updated_at) VALUES (?, 'key-1', 10.00, 'FNB', CURRENT_TIMESTAMP, "
                + "'PENDING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)";
        try (Connection c = DriverManager.getConnection(url); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, "some-other-id");
            SQLException e = assertThrows(SQLException.class, () -> ps.executeUpdate());
            assertEquals("23505", e.getSQLState());
        }
    }

    @Test
    void theDatabaseItselfRefusesAnUnknownStatus() throws SQLException {
        String sql = "INSERT INTO transaction_record (id, idempotency_key, amount, bank, transaction_time, "
                + "status, created_at, updated_at) VALUES ('id-x', 'key-x', 10.00, 'FNB', CURRENT_TIMESTAMP, "
                + "'DONE', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)";
        try (Connection c = DriverManager.getConnection(url); PreparedStatement ps = c.prepareStatement(sql)) {
            assertThrows(SQLException.class, () -> ps.executeUpdate());
        }
    }

    @Test
    void amountsFinerThanACentAreRejectedInsteadOfSilentlyRounded() {
        Transaction tx = new Transaction(new BigDecimal("10.005"), "FNB", T0);
        TransactionRecord r = TransactionRecord.pending("key-1", tx, T0);
        assertThrows(IllegalArgumentException.class, () -> store.save(r));
        assertEquals(0, store.findAll().size());
    }

    @Test
    void manyRequestsAtOnceWithTheSameKeyStoreExactlyOneRecord() throws Exception {
        int requests = 8;
        ExecutorService pool = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger saved = new AtomicInteger();
        AtomicInteger duplicates = new AtomicInteger();
        List<Future<Object>> results = new ArrayList<>();

        for (int i = 0; i < requests; i++) {
            final int n = i;
            results.add(pool.submit(() -> {
                start.await();
                try {
                    store.save(pending("storm-key", T0.plusSeconds(n)));
                    saved.incrementAndGet();
                } catch (DuplicateIdempotencyKeyException e) {
                    duplicates.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<Object> f : results) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, saved.get());
        assertEquals(requests - 1, duplicates.get());
        assertEquals(1, store.findAll().size());
    }
}
