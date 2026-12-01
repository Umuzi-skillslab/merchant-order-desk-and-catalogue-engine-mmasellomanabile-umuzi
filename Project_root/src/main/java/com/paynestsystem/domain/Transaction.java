package com.paynestsystem.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public class Transaction {

    private final BigDecimal amount;
    private final String bank;
    private final Instant timestamp;

    public Transaction(BigDecimal amount, String bank, Instant timestamp) {
        this.amount = Objects.requireNonNull(amount, "amount is required");
        this.bank = Objects.requireNonNull(bank, "bank is required");
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp is required");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }

    /** Boundary helper: the only place a double enters the system. */
    public static Transaction fromDouble(double amount, String bank, Instant timestamp) {
        return new Transaction(BigDecimal.valueOf(amount), bank, timestamp);
    }

    public BigDecimal getAmount() { return amount; }
    public String getBank() { return bank; }
    public Instant getTimestamp() { return timestamp; }
}