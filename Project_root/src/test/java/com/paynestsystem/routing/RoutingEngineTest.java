package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.BasePaymentProvider;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.rules.AbstractRoutingRule;
import com.paynestsystem.rules.BankSupportRule;
import com.paynestsystem.rules.RoutingRule;
import com.paynestsystem.rules.RuleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.paynestsystem.routing.RoutingTestSupport.standardRules;
import static com.paynestsystem.routing.RoutingTestSupport.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Routing policy tests: boundaries, priority, tie-break, fallback, failure paths,
 * and the "new provider plugs in" case.
 */
class RoutingEngineTest {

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

    // ---------- Threshold boundaries ----------

    @Test
    void amountExactlyAtThresholdIsSmallAndGoesToA() {
        RouteDecision decision = engine.route(tx("500.00", "FNB"));
        assertEquals("PROVIDER_A", decision.getSelectedProvider().getId());
    }

    @Test
    void amountJustAboveThresholdIsLargeAndGoesToB() {
        RouteDecision decision = engine.route(tx("500.01", "FNB"));
        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
        assertFalse(decision.isFallbackUsed());
    }

    @Test
    void changingTheThresholdChangesTheRoute() {
        config.setSmallAmountMax(new BigDecimal("100.00"));
        RouteDecision decision = engine.route(tx("300.00", "FNB"));
        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
    }

    // ---------- Priority ----------

    @Test
    void rulesRunInPriorityOrderEvenIfListedBackwards() {
        List<RoutingRule> backwards = new ArrayList<>(standardRules(config));
        Collections.reverse(backwards);
        DefaultRoutingEngine reversedEngine =
                new DefaultRoutingEngine(backwards, List.of(providerA, providerB), config);

        RouteDecision decision = reversedEngine.route(tx("300.00", "FNB"));

        assertEquals(List.of("BankSupportRule:MATCH", "AmountRule-SMALL:MATCH", "AmountRule-LARGE:NO_MATCH"),
                decision.getAppliedRules());
    }

    // ---------- Tie-break ----------

    @Test
    void tieBreakFollowsProviderPriorityNotRuleOrder() {
        // The rule pointing at B runs first (priority 20), but A is preferred in config.
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new NominatingRule("ToB", 20, "PROVIDER_B"),
                new NominatingRule("ToA", 25, "PROVIDER_A"));
        DefaultRoutingEngine tieEngine = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);

        RouteDecision decision = tieEngine.route(tx("300.00", "FNB"));

        assertEquals("PROVIDER_A", decision.getSelectedProvider().getId());
        assertTrue(decision.getReason().contains("tie-break"));
        assertFalse(decision.isFallbackUsed());
    }

    @Test
    void changingProviderPriorityFlipsTheTieBreak() {
        config.setProviderPriority(List.of("PROVIDER_B", "PROVIDER_A"));
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new NominatingRule("ToA", 20, "PROVIDER_A"),
                new NominatingRule("ToB", 25, "PROVIDER_B"));
        DefaultRoutingEngine tieEngine = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);

        RouteDecision decision = tieEngine.route(tx("300.00", "FNB"));

        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
    }

    // ---------- Unsupported bank ----------

    @Test
    void unsupportedBankStaysUnsupportedEvenWhenAllProvidersAreDown() {
        providerA.setAvailable(false);
        providerB.setAvailable(false);

        RouteDecision decision = engine.route(tx("300.00", "TYME"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("not supported"));
    }

    // ---------- Fallback and failure paths ----------

    @Test
    void providerDownEngagesFallbackWithReason() {
        providerA.setAvailable(false);

        RouteDecision decision = engine.route(tx("300.00", "FNB"));

        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().startsWith("Fallback engaged because"));
        assertTrue(decision.getReason().contains("PROVIDER_A is unavailable"));
    }

    @Test
    void fallbackProviderAlsoDownGivesNoProviderButFlagsFallback() {
        providerA.setAvailable(false);
        providerB.setAvailable(false);

        RouteDecision decision = engine.route(tx("300.00", "FNB"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("PROVIDER_B is unavailable"));
    }

    @Test
    void supportedBankWithNoQualifyingProviderUsesFallbackFlagAndExplainsWhy() {
        // ABSA is supported (by A) but a large amount points to B, which does not support ABSA.
        RouteDecision decision = engine.route(tx("500.01", "ABSA"));

        assertNull(decision.getSelectedProvider());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("PROVIDER_B does not support bank 'ABSA'"));
    }

    // ---------- New provider plugs in ----------

    @Test
    void providerCPlugsInWithoutChangingTheEngine() {
        ProviderC providerC = new ProviderC();
        config.setSupportedBanks(Map.of(
                "PROVIDER_A", Set.of("FNB"),
                "PROVIDER_B", Set.of("FNB"),
                "PROVIDER_C", Set.of("FNB")));
        config.setProviderPriority(List.of("PROVIDER_A", "PROVIDER_B", "PROVIDER_C"));
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, config),
                new NominatingRule("ToC", 20, "PROVIDER_C"));
        DefaultRoutingEngine engineWithC =
                new DefaultRoutingEngine(rules, List.of(providerA, providerB, providerC), config);

        RouteDecision decision = engineWithC.route(tx("300.00", "FNB"));

        assertEquals("PROVIDER_C", decision.getSelectedProvider().getId());
    }

    // ---------- Audit ----------

    @Test
    void loggerWritesOneLinePerDecision() {
        List<String> lines = new ArrayList<>();
        DecisionLogger logger = new DecisionLogger(lines::add);
        Transaction transaction = tx("300.00", "FNB");

        logger.log(transaction, engine.route(transaction), RiskLevel.LOW);

        assertEquals(1, lines.size());
        String line = lines.get(0);
        assertTrue(line.startsWith("ROUTE_DECISION"));
        assertTrue(line.contains("provider=PROVIDER_A"));
        assertTrue(line.contains("fallback=false"));
        assertTrue(line.contains("risk=LOW"));
        assertTrue(line.contains("BankSupportRule:MATCH"));
    }

    // ---------- Test helpers ----------

    /** A primary rule that always matches and points at one provider. */
    private static class NominatingRule extends AbstractRoutingRule {
        private final String providerId;

        NominatingRule(String name, int priority, String providerId) {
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

    /** A third provider, to prove new providers need no engine changes. */
    private static class ProviderC extends BasePaymentProvider {
        ProviderC() {
            super("PROVIDER_C", "Provider C");
        }
    }
}