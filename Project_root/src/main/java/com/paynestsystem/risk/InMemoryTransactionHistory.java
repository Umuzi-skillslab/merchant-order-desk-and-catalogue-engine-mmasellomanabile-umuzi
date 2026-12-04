package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.util.BankNames;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Simple in-memory history, enough for demos and tests.
 * Banks are compared in normalised form, the same way routing compares them.
 */
public class InMemoryTransactionHistory implements TransactionHistory {

    private final List<Transaction> attempts = new CopyOnWriteArrayList<>();

    /** Recording the same Transaction instance twice keeps one entry (re-scoring is not a new attempt). */
    @Override
    public synchronized void record(Transaction transaction) {
        for (Transaction t : attempts) {
            if (t == transaction) {
                return;
            }
        }
        attempts.add(transaction);
    }

    @Override
    public int countInWindow(String bank, Instant end, Duration window) {
        String key = BankNames.normalise(bank);
        Instant start = end.minus(window);
        int count = 0;
        for (Transaction t : attempts) {
            boolean sameBank = t.getBank().equals(key);
            boolean inWindow = t.getTimestamp().isAfter(start) && !t.getTimestamp().isAfter(end);
            if (sameBank && inWindow) {
                count++;
            }
        }
        return count;
    }
}
