package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;

import java.time.Duration;
import java.time.Instant;

/**
 * Small history provider used for velocity (frequency) checks.
 */
public interface TransactionHistory {

    /** Remember a transaction attempt. */
    void record(Transaction transaction);

    /**
     * Counts recorded attempts for the bank whose timestamp falls in
     * (end - window, end], i.e. including 'end' itself.
     */
    int countInWindow(String bank, Instant end, Duration window);
}