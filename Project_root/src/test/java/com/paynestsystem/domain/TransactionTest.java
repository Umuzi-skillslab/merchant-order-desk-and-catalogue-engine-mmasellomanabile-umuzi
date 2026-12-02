package com.paynestsystem.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Transaction validation, bank normalisation and the double boundary. */
class TransactionTest {

    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    @Test
    void zeroAmountIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(BigDecimal.ZERO, "FNB", T0));
    }

    @Test
    void negativeAmountIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Transaction(new BigDecimal("-1.00"), "FNB", T0));
    }

    @Test
    void nullFieldsAreRejected() {
        assertThrows(NullPointerException.class, () -> new Transaction(null, "FNB", T0));
        assertThrows(NullPointerException.class, () -> new Transaction(BigDecimal.ONE, null, T0));
        assertThrows(NullPointerException.class, () -> new Transaction(BigDecimal.ONE, "FNB", null));
    }

    @Test
    void bankIsTrimmedUpperCasedAndSpacesCollapsed() {
        assertEquals("FNB", new Transaction(BigDecimal.ONE, "  fnb ", T0).getBank());
        assertEquals("STANDARD BANK", new Transaction(BigDecimal.ONE, " Standard   Bank ", T0).getBank());
    }

    @Test
    void fromDoubleRoundsToCentsSoBinaryNoiseDoesNotLeakIn() {
        Transaction t = Transaction.fromDouble(0.1 + 0.2, "FNB", T0);
        assertEquals(new BigDecimal("0.30"), t.getAmount());
    }

    @Test
    void fromDoubleKeepsTwoDecimalAmountsExact() {
        assertEquals(new BigDecimal("500.01"), Transaction.fromDouble(500.01, "FNB", T0).getAmount());
    }
}
