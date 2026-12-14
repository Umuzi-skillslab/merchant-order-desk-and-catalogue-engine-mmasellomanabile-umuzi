package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.BasePaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.rules.AbstractRoutingRule;
import com.paynestsystem.rules.AmountRoutingRule;
import com.paynestsystem.rules.BankSupportRule;
import com.paynestsystem.rules.FallbackRule;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleType;
import com.paynestsystem.rules.StandardRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.paynestsystem.routing.RoutingTestSupport.standardRules;
import static com.paynestsystem.routing.RoutingTestSupport.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Engine guarantees under odd wiring and odd input: required gate, bank normalisation,
 * fallback never re-tries a failed provider, generic gate wording, equal priorities,
 * missing providers, and a Provider C tier plugging in.
 */
class RoutingEngineEdgeCaseTest {

    private RoutingConfig config;
    private ProviderA providerA;
    private ProviderB providerB;
    private DefaultRoutingEngine engine;

    @BeforeEach
    void setUp() {
        config = new RoutingConfig();
        providerA = new ProviderA();
        providerB = new ProviderB();
        engine = new DefaultRoutingEngine(standardRules(config), List.of(providerA, providerB), config);
    }

    private static int occurrences(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            count++;
        }
        return count;
    }

    // ---------- Wiring is checked up front ----------

    @Test
    void engineWithoutAGateRuleIsRefusedSoUnsupportedBanksCannotReachFallback() {
        List<RoutingRule> noGate = List.of(AmountRoutingRule.small(20, config), new FallbackRule(90, config));
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(noGate, List.of(providerA, providerB), config));
    }

    @Test
    void engineWithNoRulesAtAllIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(List.of(), List.of(providerA, providerB), config));
    }

    @Test
    void duplicateProviderIdsAreRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> new DefaultRoutingEngine(standardRules(config), List.of(providerA, new ProviderA()), config));
    }

    @Test
    void invalidConfigIsRefusedWhenTheEngineIsBuilt() {
        config.setMediumRiskAmount(new BigDecimal("999999.00"));
        assertThrows(IllegalStateException.class,
                () -> new DefaultRoutingEngine(standardRules(config), List.of(providerA, providerB), config));
    }

    // ---------- Bank normalisation ----------

    @Test
    void bankWithSpacesAndLowerCaseRoutesLikeTheCleanName() {
        RouteDecision decision = engine.route(tx("300.00", "  fnb "));
        assertEquals("PROVIDER_A", decision.getSelectedProvider().getId());
        assertFalse(decision.isFallbackUsed());
    }

    @Test
    void multiWordBankIsMatchedAfterNormalisation() {
        RouteDecision decision = engine.route(tx("600.00", "standard   bank"));
        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
    }

    @Test
    void blankBankIsUnsupportedNotAFallback() {
        RouteDecision decision = engine.route(tx("300.00", "   "));
        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
    }

    // ---------- Fallback honesty ----------

    @Test
    void fallbackDoesNotRetryTheProviderThatJustFailedAsPrimary() {
        providerB.setAvailable(false);

        RouteDecision decision = engine.route(tx("600.00", "FNB"));  // large -> B, fallback is also B

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("PROVIDER_B is unavailable"));
        assertTrue(decision.getReason().contains("already tried"));
        assertEquals(1, occurrences(decision.getReason(), "PROVIDER_B is unavailable"),
                "the same failure must not be repeated in the reason");
    }

    @Test
    void fallbackRuleThatCannotServeIsMarkedInTheTrace() {
        providerA.setAvailable(false);
        providerB.setAvailable(false);

        RouteDecision decision = engine.route(tx("300.00", "FNB"));

        assertTrue(decision.getAppliedRules().contains("FallbackRule:MATCH_NOT_SERVED"));
        assertFalse(decision.getAppliedRules().contains("FallbackRule:MATCH"));
    }

    @Test
    void servedFallbackIsMarkedMatch() {
        providerA.setAvailable(false);
        RouteDecision decision = engine.route(tx("300.00", "FNB"));
        assertTrue(decision.getAppliedRules().contains("FallbackRule:MATCH"));
    }

    @Test
    void noFallbackRuleRegisteredIsStatedInTheReason() {
        List<RoutingRule> noFallback = List.of(
                new BankSupportRule(10, config), AmountRoutingRule.small(20, config), AmountRoutingRule.large(30, config));
        DefaultRoutingEngine e = new DefaultRoutingEngine(noFallback, List.of(providerA, providerB), config);
        providerA.setAvailable(false);

        RouteDecision decision = e.route(tx("300.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("no fallback rule configured"));
    }

    @Test
    void reasonNeverEndsWithEmptyBracketsOrStartsWithABlankCause() {
        List<RoutingRule> gateOnly = List.of(new BankSupportRule(10, config), new NamelessPrimary());
        DefaultRoutingEngine e = new DefaultRoutingEngine(gateOnly, List.of(providerA, providerB), config);

        RouteDecision decision = e.route(tx("300.00", "FNB"));

        assertFalse(decision.getReason().contains("because ;"));
        assertFalse(decision.getReason().contains("()"));
        assertTrue(decision.getReason().contains("NamelessPrimary matched but names no provider"));
    }

    // ---------- Providers missing ----------

    @Test
    void nominatedProviderThatIsNotRegisteredIsReportedAndFallbackServes() {
        DefaultRoutingEngine onlyB = new DefaultRoutingEngine(standardRules(config), List.of(providerB), config);

        RouteDecision decision = onlyB.route(tx("300.00", "FNB"));   // small -> A, which is not registered

        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("PROVIDER_A is not registered"));
    }

    // ---------- Gate wording is the gate's own ----------

    @Test
    void aDifferentGateExplainsItselfAndNeverTalksAboutBanks() {
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new CurrencyGate(15),
                AmountRoutingRule.small(20, config),
                new FallbackRule(90, config));
        DefaultRoutingEngine e = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);

        RouteDecision decision = e.route(tx("300.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("currency is not accepted"));
        assertFalse(decision.getReason().contains("bank"));
        assertEquals(List.of("BankSupportRule:MATCH", "CurrencyGate:NO_MATCH"), decision.getAppliedRules());
    }

    // ---------- Ordering and conflict policy ----------

    @Test
    void equalPrioritiesKeepTheOrderTheyWereSupplied() {
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new Nominating("First", 20, "PROVIDER_A"),
                new Nominating("Second", 20, "PROVIDER_B"));
        DefaultRoutingEngine e = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);

        RouteDecision decision = e.route(tx("300.00", "FNB"));

        assertEquals(List.of("BankSupportRule:MATCH", "First:MATCH", "Second:MATCH"), decision.getAppliedRules());
    }

    @Test
    void tieBreakReasonNamesTheWinnerAndTheProvidersItBeat() {
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new Nominating("ToB", 20, "PROVIDER_B"),
                new Nominating("ToA", 25, "PROVIDER_A"));
        DefaultRoutingEngine e = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);

        RouteDecision decision = e.route(tx("300.00", "FNB"));

        assertEquals("PROVIDER_A", decision.getSelectedProvider().getId());
        assertTrue(decision.getReason().contains("chose PROVIDER_A over [PROVIDER_B]"));
    }

    @Test
    void aTieBetweenOnlyUnlistedProvidersIsStillDeterministic() {
        config.setProviderPriority(List.of());
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new Nominating("ToB", 20, "PROVIDER_B"),
                new Nominating("ToA", 25, "PROVIDER_A"));
        DefaultRoutingEngine e = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);

        for (int i = 0; i < 5; i++) {
            assertEquals("PROVIDER_A", e.route(tx("300.00", "FNB")).getSelectedProvider().getId());
        }
    }

        @Test
    void whenQualifyingProvidersAreNotInProviderPriorityTheAlphabeticalIdDecides() {
        config.setProviderPriority(List.of()); // neither provider is listed
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new Nominating("ToB", 20, "PROVIDER_B"),   // B is nominated first
                new Nominating("ToA", 25, "PROVIDER_A"));
        DefaultRoutingEngine e = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);

        RouteDecision decision = e.route(tx("300.00", "FNB"));

        assertEquals("PROVIDER_A", decision.getSelectedProvider().getId()); // A comes before B alphabetically
        assertTrue(decision.getReason().contains("chose PROVIDER_A over [PROVIDER_B]"));
    }

    // ---------- Provider C: new tier plugs in, engine untouched ----------

    @Test
    void providerCTopTierWinsOverTheLargeBandByConfiguredPreference() {
        ProviderC providerC = new ProviderC();
        config.setSupportedBanks(Map.of(
                "PROVIDER_A", Set.of("FNB"), "PROVIDER_B", Set.of("FNB"), "PROVIDER_C", Set.of("FNB")));
        config.setProviderPriority(List.of("PROVIDER_C", "PROVIDER_A", "PROVIDER_B"));

         AmountRoutingRule huge = AmountRoutingRule.topTier(StandardRules.AMOUNT_TOP_TIER_PRIORITY, config);   

        List<RoutingRule> rules = new java.util.ArrayList<>(standardRules(config));
        rules.add(huge);
        DefaultRoutingEngine withC = new DefaultRoutingEngine(rules, List.of(providerA, providerB, providerC), config);

        RouteDecision huge1 = withC.route(tx("10000.01", "FNB"));
        RouteDecision large = withC.route(tx("600.00", "FNB"));
        RouteDecision small = withC.route(tx("300.00", "FNB"));

        assertEquals("PROVIDER_C", huge1.getSelectedProvider().getId());
        assertTrue(huge1.getReason().contains("chose PROVIDER_C over [PROVIDER_B]"));
        assertEquals("PROVIDER_B", large.getSelectedProvider().getId());   // unchanged behaviour
        assertEquals("PROVIDER_A", small.getSelectedProvider().getId());   // unchanged behaviour
    }

    // ---------- Test helpers ----------

    private static class Nominating extends AbstractRoutingRule {
        private final String providerId;

        Nominating(String name, int priority, String providerId) {
            super(name, priority, RuleType.PRIMARY);
            this.providerId = providerId;
        }

        @Override
        public boolean matches(Transaction transaction) {
            return true;
        }

        @Override
        public Optional<String> providerId() {
            return Optional.of(providerId);
        }
    }

    /** A primary rule that matches but forgets to name a provider (a wiring mistake). */
    private static class NamelessPrimary extends AbstractRoutingRule {
        NamelessPrimary() {
            super("NamelessPrimary", 20, RuleType.PRIMARY);
        }

        @Override
        public boolean matches(Transaction transaction) {
            return true;
        }
    }

    /** A second gate with its own wording. */
    private static class CurrencyGate extends AbstractRoutingRule {
        CurrencyGate(int priority) {
            super("CurrencyGate", priority, RuleType.GATE);
        }

        @Override
        public boolean matches(Transaction transaction) {
            return false;
        }

        @Override
        public String failureReason(Transaction transaction) {
            return "currency is not accepted";
        }
    }

    private static class ProviderC extends BasePaymentProvider {
        ProviderC() {
            super("PROVIDER_C", "Provider C");
        }
    }
}
