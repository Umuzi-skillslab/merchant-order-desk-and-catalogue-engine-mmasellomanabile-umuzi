package com.paynestsystem.domain;

import com.paynestsystem.util.BankNames;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * One routable payment attempt: amount, bank and time.
 * The bank is normalised on construction (see BankNames), so " fnb " and "FNB"
 * are the same bank everywhere (routing, risk history, audit log).
 */
public class Transaction {

    private final BigDecimal amount;
    private final String bank;
    private final Instant timestamp;

    public Transaction(BigDecimal amount, String bank, Instant timestamp) {
        this.amount = Objects.requireNonNull(amount, "amount is required");
        this.bank = BankNames.normalise(Objects.requireNonNull(bank, "bank is required"));
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp is required");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
    }

  
    public static Transaction fromDouble(double amount, String bank, Instant timestamp) {
        BigDecimal exact = BigDecimal.valueOf(amount).setScale(2, java.math.RoundingMode.HALF_UP);
        return new Transaction(exact, bank, timestamp);
    }

    public BigDecimal getAmount() { return amount; }
    public String getBank() { return bank; }
    public Instant getTimestamp() { return timestamp; }
}
