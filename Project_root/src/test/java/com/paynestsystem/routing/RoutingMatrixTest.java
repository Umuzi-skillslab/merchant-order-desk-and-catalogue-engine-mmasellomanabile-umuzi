package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.paynestsystem.routing.RoutingTestSupport.standardRules;
import static com.paynestsystem.routing.RoutingTestSupport.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression harness: one table of (amount, bank, A up, B up) -> (provider, fallbackUsed).
 * Change a threshold, bank list or rule and a row here goes red with its own label.
 *
 * Defaults: small <= 500.00 -> A, large -> B, fallback -> B.
 * A supports FNB, ABSA, NEDBANK. B supports FNB, STANDARD BANK, CAPITEC.
 */
class RoutingMatrixTest {

    /** amount, bank, aUp, bUp, expected provider ("NONE" for no provider), expected fallbackUsed */
    private static final Object[][] MATRIX = {
            {"300.00",   "FNB",           true,  true,  "PROVIDER_A", false},
            {"500.00",   "FNB",           true,  true,  "PROVIDER_A", false},
            {"500.01",   "FNB",           true,  true,  "PROVIDER_B", false},
            {"300.00",   "ABSA",          true,  true,  "PROVIDER_A", false},
            {"600.00",   "ABSA",          true,  true,  "NONE",       true},   // B cannot take ABSA, fallback is B
            {"300.00",   "CAPITEC",       true,  true,  "PROVIDER_B", true},   // A cannot take CAPITEC
            {"600.00",   "CAPITEC",       true,  true,  "PROVIDER_B", false},
            {"300.00",   "STANDARD BANK", true,  true,  "PROVIDER_B", true},
            {"300.00",   "NEDBANK",       false, true,  "NONE",       true},   // A down, B cannot take NEDBANK
            {"300.00",   "FNB",           false, true,  "PROVIDER_B", true},
            {"600.00",   "FNB",           false, true,  "PROVIDER_B", false},  // A down is irrelevant for large
            {"600.00",   "FNB",           true,  false, "NONE",       true},   // B down, fallback is B too
            {"300.00",   "FNB",           false, false, "NONE",       true},
            {"300.00",   "CAPITEC",       true,  false, "NONE",       true},
            {"300.00",   "TYME",          true,  true,  "NONE",       false},  // unsupported: never fallback
            {"300.00",   "TYME",          false, false, "NONE",       false},
            {"99999.00", "TYME",          true,  true,  "NONE",       false},
    };

    @Test
    void everyRowOfTheRoutingMatrixHolds() {
        for (Object[] row : MATRIX) {
            String label = row[0] + " " + row[1] + " aUp=" + row[2] + " bUp=" + row[3];
            RoutingConfig config = new RoutingConfig();
            ProviderA a = new ProviderA();
            ProviderB b = new ProviderB();
            a.setAvailable((boolean) row[2]);
            b.setAvailable((boolean) row[3]);
            DefaultRoutingEngine engine = new DefaultRoutingEngine(standardRules(config), List.of(a, b), config);

            RouteDecision decision = engine.route(tx((String) row[0], (String) row[1]));

            String provider = decision.getSelectedProvider() == null ? "NONE" : decision.getSelectedProvider().getId();
            assertEquals(row[4], provider, "provider for " + label);
            assertEquals(row[5], decision.isFallbackUsed(), "fallbackUsed for " + label);
        }
    }

    @Test
    void noRowEverHasFallbackTrueForAnUnsupportedBankOrFalseWithoutAProviderForASupportedOne() {
        // Invariants the brief states, checked across the whole table.
        for (Object[] row : MATRIX) {
            boolean unsupported = "TYME".equals(row[1]);
            boolean noProvider = "NONE".equals(row[4]);
            boolean fallback = (boolean) row[5];
            if (unsupported) {
                assertEquals(false, fallback, "unsupported bank must not use fallback: " + row[0] + " " + row[1]);
            }
            if (!unsupported && noProvider) {
                assertEquals(true, fallback, "supported bank with no provider must report fallback: " + row[0] + " " + row[1]);
            }
        }
    }

    @Test
    void everyDecisionHasAReadableReasonAndANonEmptyTrace() {
        for (Object[] row : MATRIX) {
            RoutingConfig config = new RoutingConfig();
            ProviderA a = new ProviderA();
            ProviderB b = new ProviderB();
            a.setAvailable((boolean) row[2]);
            b.setAvailable((boolean) row[3]);
            DefaultRoutingEngine engine = new DefaultRoutingEngine(standardRules(config), List.of(a, b), config);

            RouteDecision decision = engine.route(tx((String) row[0], (String) row[1]));

            String label = row[0] + " " + row[1];
            assertEquals(false, decision.getReason() == null || decision.getReason().isBlank(), "reason for " + label);
            assertEquals(false, decision.getReason().contains("TODO"), "no placeholder text for " + label);
            assertEquals(false, decision.getAppliedRules().isEmpty(), "trace for " + label);
        }
    }
}
