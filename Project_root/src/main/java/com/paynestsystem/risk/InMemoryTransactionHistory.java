package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Simple in-memory history, enough for demos and tests.
 */
public class InMemoryTransactionHistory implements TransactionHistory {

    private final List<Transaction> attempts = new CopyOnWriteArrayList<>();

    @Override
    public void record(Transaction transaction) {
        attempts.add(transaction);
    }

    @Override
    public int countInWindow(String bank, Instant end, Duration window) {
        Instant start = end.minus(window);
        int count = 0;
        for (Transaction t : attempts) {
            boolean sameBank = t.getBank().equalsIgnoreCase(bank);
            boolean inWindow = t.getTimestamp().isAfter(start) && !t.getTimestamp().isAfter(end);
            if (sameBank && inWindow) {
                count++;
            }
        }
        return count;
    }
}