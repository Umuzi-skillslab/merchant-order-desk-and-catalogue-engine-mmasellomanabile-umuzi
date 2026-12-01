package com.paynestsystem.risk;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Risk mapping tests: amount tiers, velocity window, and "higher signal wins".
 * Defaults: medium >= R5,000, high >= R20,000; window 10 min; medium at 3 attempts, high at 5.
 */
class BasicRiskEvaluatorTest {

    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    private RoutingConfig config;
    private BasicRiskEvaluator evaluator;

    @BeforeEach
    void setUp() {
        config = new RoutingConfig();
        evaluator = new BasicRiskEvaluator(config, new InMemoryTransactionHistory());
    }

    private Transaction tx(String amount, String bank, long minutesAfterT0) {
        return new Transaction(new BigDecimal(amount), bank, T0.plusSeconds(minutesAfterT0 * 60));
    }

    // ---------- Amount tiers (boundaries) ----------

    @Test
    void justBelowMediumAmountIsLow() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("4999.99", "FNB", 0)));
    }

    @Test
    void atMediumAmountIsMedium() {
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("5000.00", "FNB", 0)));
    }

    @Test
    void justBelowHighAmountIsMedium() {
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("19999.99", "FNB", 0)));
    }

    @Test
    void atHighAmountIsHigh() {
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("20000.00", "FNB", 0)));
    }

    @Test
    void changingTheMediumThresholdChangesTheRisk() {
        config.setMediumRiskAmount(new BigDecimal("1000.00"));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("1500.00", "FNB", 0)));
    }

    // ---------- Velocity ----------

    @Test
    void thirdAttemptInWindowIsMedium() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 1)));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB", 2)));
    }

    @Test
    void fifthAttemptInWindowIsHigh() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 1)));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB", 2)));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("100.00", "FNB", 3)));
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("100.00", "FNB", 4)));
    }

    @Test
    void attemptsOutsideTheWindowAreNotCounted() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 11)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 22)));
    }

    @Test
    void attemptExactlyOneWindowAgoIsNotCounted() {
        // Window is (end - 10 min, end]: the attempt at minute 0 drops out at minute 10.
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 5)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 10)));
    }

    @Test
    void velocityIsCountedPerBank() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "FNB", 0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "ABSA", 1)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("100.00", "CAPITEC", 2)));
    }

    // ---------- Higher signal wins ----------

    @Test
    void highAmountWinsOverLowVelocity() {
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("25000.00", "FNB", 0)));
    }

    @Test
    void highVelocityWinsOverLowAmount() {
        for (int i = 0; i < 4; i++) {
            evaluator.evaluate(tx("50.00", "FNB", i));
        }
        assertEquals(RiskLevel.HIGH, evaluator.evaluate(tx("50.00", "FNB", 4)));
    }
}