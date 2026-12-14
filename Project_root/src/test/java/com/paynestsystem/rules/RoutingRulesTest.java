package com.paynestsystem.rules;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each rule on its own: predicate, type, provider link and (for gates) failure reason. */
class RoutingRulesTest {

    private RoutingConfig config;

    @BeforeEach
    void setUp() {
        config = new RoutingConfig();
    }

    private static Transaction tx(String amount, String bank) {
        return new Transaction(new BigDecimal(amount), bank, Instant.parse("2026-11-30T10:00:00Z"));
    }

    // ---------- AmountRoutingRule ----------

    @Test
    void smallRuleMatchesUpToAndIncludingTheThreshold() {
        AmountRoutingRule small = AmountRoutingRule.small(20, config);
        assertTrue(small.matches(tx("499.99", "FNB")));
        assertTrue(small.matches(tx("500.00", "FNB")));
        assertFalse(small.matches(tx("500.01", "FNB")));
    }

    @Test
    void largeRuleMatchesOnlyAboveTheThreshold() {
        AmountRoutingRule large = AmountRoutingRule.large(30, config);
        assertFalse(large.matches(tx("500.00", "FNB")));
        assertTrue(large.matches(tx("500.01", "FNB")));
    }

    @Test
    void smallAndLargeNeverBothMatchTheSameAmount() {
        AmountRoutingRule small = AmountRoutingRule.small(20, config);
        AmountRoutingRule large = AmountRoutingRule.large(30, config);
        for (String amount : new String[]{"0.01", "499.99", "500.00", "500.01", "99999.00"}) {
            assertTrue(small.matches(tx(amount, "FNB")) != large.matches(tx(amount, "FNB")),
                    "exactly one band must match " + amount);
        }
    }

    @Test
    void amountRulesPointAtTheConfiguredProviders() {
        assertEquals(Optional.of("PROVIDER_A"), AmountRoutingRule.small(20, config).providerId());
        assertEquals(Optional.of("PROVIDER_B"), AmountRoutingRule.large(30, config).providerId());
        config.setSmallAmountProviderId("PROVIDER_C");
        assertEquals(Optional.of("PROVIDER_C"), AmountRoutingRule.small(20, config).providerId());
    }

    @Test
    void amountRulesAreTypedPrimary() {
        assertEquals(RuleType.PRIMARY, AmountRoutingRule.small(20, config).type());
        assertEquals(RuleType.PRIMARY, AmountRoutingRule.large(30, config).type());
    }

    @Test
    void aNewAmountTierIsJustANewInstanceNoExistingClassChanges() {
        AmountRoutingRule huge = AmountRoutingRule.topTier(25, config);
        assertTrue(huge.matches(tx("10000.01", "FNB")));
        assertFalse(huge.matches(tx("10000.00", "FNB")));
        assertEquals(Optional.of("PROVIDER_C"), huge.providerId());
    }

    @Test
    void changingTheTopTierThresholdMovesTheBoundary() {
        config.setTopTierAmountMin(new BigDecimal("8000.00"));
        AmountRoutingRule top = AmountRoutingRule.topTier(25, config);
        assertTrue(top.matches(tx("8000.01", "FNB")));
        assertFalse(top.matches(tx("8000.00", "FNB")));
    }


    // ---------- BankSupportRule ----------

    @Test
    void bankSupportRuleMatchesBanksAnyProviderSupports() {
        BankSupportRule gate = new BankSupportRule(10, config);
        assertTrue(gate.matches(tx("100.00", "ABSA")));      // A only
        assertTrue(gate.matches(tx("100.00", "CAPITEC")));   // B only
        assertTrue(gate.matches(tx("100.00", "FNB")));       // both
        assertFalse(gate.matches(tx("100.00", "TYME")));
    }

    @Test
    void bankSupportRuleIsAGateAndHasNoProvider() {
        BankSupportRule gate = new BankSupportRule(10, config);
        assertEquals(RuleType.GATE, gate.type());
        assertEquals(Optional.empty(), gate.providerId());
    }

    @Test
    void bankSupportRuleExplainsItsOwnFailure() {
        BankSupportRule gate = new BankSupportRule(10, config);
        assertEquals("bank 'TYME' is not supported by any provider", gate.failureReason(tx("100.00", "TYME")));
    }

    @Test
    void bankMatchingIgnoresCaseAndSurroundingSpace() {
        BankSupportRule gate = new BankSupportRule(10, config);
        assertTrue(gate.matches(tx("100.00", " fnb ")));
        assertTrue(gate.matches(tx("100.00", "standard bank")));
    }

    // ---------- FallbackRule ----------

    @Test
    void fallbackRuleMatchesWhenTheFallbackProviderSupportsTheBank() {
        FallbackRule fallback = new FallbackRule(90, config);
        assertTrue(fallback.matches(tx("100.00", "CAPITEC")));  // B supports it
        assertFalse(fallback.matches(tx("100.00", "ABSA")));    // B does not
    }

    @Test
    void fallbackRulePointsAtTheConfiguredFallbackProvider() {
        FallbackRule fallback = new FallbackRule(90, config);
        assertEquals(RuleType.FALLBACK, fallback.type());
        assertEquals(Optional.of("PROVIDER_B"), fallback.providerId());
        config.setFallbackProviderId("PROVIDER_A");
        assertEquals(Optional.of("PROVIDER_A"), fallback.providerId());
        assertTrue(fallback.matches(tx("100.00", "ABSA")));
    }

    // ---------- StandardRules ----------

    @Test
    void standardRulesHaveDistinctPrioritiesInTheDocumentedOrder() {
        var rules = StandardRules.create(config);
        assertEquals(4, rules.size());
        assertEquals(10, StandardRules.BANK_GATE_PRIORITY);
        assertTrue(StandardRules.BANK_GATE_PRIORITY < StandardRules.AMOUNT_SMALL_PRIORITY);
        assertTrue(StandardRules.AMOUNT_SMALL_PRIORITY < StandardRules.AMOUNT_LARGE_PRIORITY);
        assertTrue(StandardRules.AMOUNT_LARGE_PRIORITY < StandardRules.FALLBACK_PRIORITY);
    }
}
