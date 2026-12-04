package com.paynestsystem.risk;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Risk regression harness: amount tier x attempt count matrix, config changes,
 * history behaviour and the assessment that explains each level.
 * Defaults: medium >= 5000.00, high >= 20000.00, window 10 min, medium at 3 attempts, high at 5.
 */
class RiskMatrixTest {

    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    private RoutingConfig config;
    private BasicRiskEvaluator evaluator;

    @BeforeEach
    void setUp() {
        config = new RoutingConfig();
        evaluator = new BasicRiskEvaluator(config, new InMemoryTransactionHistory());
    }

    private Transaction tx(String amount, String bank, long minutes) {
        return new Transaction(new BigDecimal(amount), bank, T0.plusSeconds(minutes * 60));
    }

    /** Makes (attempts - 1) earlier small attempts, then scores the final one. */
    private RiskLevel finalAttemptRisk(RoutingConfig cfg, int attempts, String amount) {
        BasicRiskEvaluator fresh = new BasicRiskEvaluator(cfg, new InMemoryTransactionHistory());
        for (int i = 0; i < attempts - 1; i++) {
            fresh.evaluate(tx("10.00", "FNB", i));
        }
        return fresh.evaluate(tx(amount, "FNB", attempts - 1));
    }

    // ---------- Matrix: columns are 1, 3 and 5 attempts ----------

    @Test
    void amountTimesVelocityMatrix() {
        String[] amounts = {"4999.99", "5000.00", "19999.99", "20000.00"};
        int[] attempts = {1, 3, 5};
        RiskLevel[][] expected = {
                {RiskLevel.LOW,    RiskLevel.MEDIUM, RiskLevel.HIGH},
                {RiskLevel.MEDIUM, RiskLevel.MEDIUM, RiskLevel.HIGH},
                {RiskLevel.MEDIUM, RiskLevel.MEDIUM, RiskLevel.HIGH},
                {RiskLevel.HIGH,   RiskLevel.HIGH,   RiskLevel.HIGH},
        };
        for (int a = 0; a < amounts.length; a++) {
            for (int n = 0; n < attempts.length; n++) {
                assertEquals(expected[a][n], finalAttemptRisk(config, attempts[n], amounts[a]),
                        "amount " + amounts[a] + " after " + attempts[n] + " attempt(s)");
            }
        }
    }

    // ---------- Config changes move the result ----------

    @Test
    void changingTheHighThresholdChangesTheRisk() {
        config.setHighRiskAmount(new BigDecimal("10000.00"));
        assertEquals(RiskLevel.HIGH, finalAttemptRisk(config, 1, "10000.00"));
        assertEquals(RiskLevel.MEDIUM, finalAttemptRisk(config, 1, "9999.99"));
    }

    @Test
    void changingTheVelocityMediumCountChangesTheRisk() {
        config.setVelocityMediumCount(2);
        assertEquals(RiskLevel.MEDIUM, finalAttemptRisk(config, 2, "10.00"));
    }

    @Test
    void changingTheVelocityHighCountChangesTheRisk() {
        config.setVelocityHighCount(4);
        assertEquals(RiskLevel.HIGH, finalAttemptRisk(config, 4, "10.00"));
    }

    @Test
    void aShorterWindowForgetsEarlierAttempts() {
        config.setVelocityWindow(Duration.ofMinutes(2));
        // minutes 0, 1, 2: only (0, 2] counts, so 2 attempts, still LOW
        assertEquals(RiskLevel.LOW, finalAttemptRisk(config, 3, "10.00"));
    }

    @Test
    void invalidConfigIsRefusedWhenTheEvaluatorIsBuilt() {
        config.setVelocityMediumCount(9);
        assertThrows(IllegalStateException.class,
                () -> new BasicRiskEvaluator(config, new InMemoryTransactionHistory()));
    }

    // ---------- History behaviour ----------

    @Test
    void scoringTheSameTransactionAgainIsNotANewAttempt() {
        Transaction t = tx("10.00", "FNB", 0);
        for (int i = 0; i < 6; i++) {
            assertEquals(RiskLevel.LOW, evaluator.evaluate(t));
        }
        assertEquals(1, evaluator.assess(t).attempts());
    }

    @Test
    void sameBankWrittenDifferentlyIsCountedTogether() {
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("10.00", "FNB", 0)));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("10.00", " fnb ", 1)));
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(tx("10.00", "Fnb", 2)));
    }

    @Test
    void attemptsFromOtherBanksDoNotCount() {
        evaluator.evaluate(tx("10.00", "ABSA", 0));
        evaluator.evaluate(tx("10.00", "ABSA", 1));
        evaluator.evaluate(tx("10.00", "ABSA", 2));
        assertEquals(RiskLevel.LOW, evaluator.evaluate(tx("10.00", "FNB", 3)));
    }

    @Test
    void anEarlierTimestampDoesNotCountLaterAttempts() {
        evaluator.evaluate(tx("10.00", "FNB", 5));
        RiskAssessment a = evaluator.assess(tx("10.00", "FNB", 0));
        assertEquals(1, a.attempts());
    }

    // ---------- The assessment explains the level ----------

    @Test
    void assessmentCarriesTheSignalsAndAReadableReason() {
        evaluator.evaluate(tx("10.00", "FNB", 0));
        evaluator.evaluate(tx("10.00", "FNB", 1));

        RiskAssessment a = evaluator.assess(tx("25000.00", "FNB", 2));

        assertEquals(RiskLevel.HIGH, a.level());
        assertEquals(RiskLevel.HIGH, a.amountTier());
        assertEquals(RiskLevel.MEDIUM, a.velocityTier());
        assertEquals(3, a.attempts());
        assertTrue(a.reason().contains("amount 25000.00 -> HIGH"));
        assertTrue(a.reason().contains("3 attempt(s) from FNB"));
        assertTrue(a.reason().contains("higher signal wins: HIGH"));
    }

    @Test
    void thresholdsInTheReasonComeFromConfig() {
        config.setMediumRiskAmount(new BigDecimal("1000.00"));
        RiskAssessment a = evaluator.assess(tx("10.00", "FNB", 0));
        assertTrue(a.reason().contains("medium >= 1000.00"));
    }

    @Test
    void evaluateAndAssessAgreeOnTheLevel() {
        Transaction t = tx("7000.00", "FNB", 0);
        assertEquals(RiskLevel.MEDIUM, evaluator.evaluate(t));
        assertEquals(RiskLevel.MEDIUM, evaluator.assess(t).level());
    }
}
