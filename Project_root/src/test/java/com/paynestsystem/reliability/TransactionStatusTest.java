package com.paynestsystem.reliability;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The status grammar: which moves are allowed and which are impossible. */
class TransactionStatusTest {

    @Test
    void pendingCanBeRoutedOrFailed() {
        assertTrue(TransactionStatus.PENDING.canMoveTo(TransactionStatus.ROUTED));
        assertTrue(TransactionStatus.PENDING.canMoveTo(TransactionStatus.FAILED));
    }

    @Test
    void routedCanBeCompletedOrFailed() {
        assertTrue(TransactionStatus.ROUTED.canMoveTo(TransactionStatus.COMPLETED));
        assertTrue(TransactionStatus.ROUTED.canMoveTo(TransactionStatus.FAILED));
    }

    @Test
    void pendingCannotSkipStraightToCompleted() {
        assertFalse(TransactionStatus.PENDING.canMoveTo(TransactionStatus.COMPLETED));
    }

    @Test
    void routedCannotGoBackToPending() {
        assertFalse(TransactionStatus.ROUTED.canMoveTo(TransactionStatus.PENDING));
    }

    @Test
    void completedAndFailedAreFinalAndMoveNowhere() {
        for (TransactionStatus final_ : new TransactionStatus[]{TransactionStatus.COMPLETED, TransactionStatus.FAILED}) {
            assertTrue(final_.isFinal());
            for (TransactionStatus next : TransactionStatus.values()) {
                assertFalse(final_.canMoveTo(next), final_ + " must not move to " + next);
            }
        }
    }

    @Test
    void onlyCompletedAndFailedAreFinal() {
        assertFalse(TransactionStatus.PENDING.isFinal());
        assertFalse(TransactionStatus.ROUTED.isFinal());
        assertEquals(4, TransactionStatus.values().length);
    }
}
