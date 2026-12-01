package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.risk.RiskLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.paynestsystem.routing.RoutingTestSupport.standardRules;
import static com.paynestsystem.routing.RoutingTestSupport.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DEMONSTRATION: the three required scenarios, wired end to end
 * (engine + risk evaluator + logger). Each scenario prints its audit line
 * to the console and asserts the outcome.
 */
class RoutingScenariosTest {

    private RoutingConfig config;
    private ProviderA providerA;
    private ProviderB providerB;
    private DefaultRoutingEngine engine;
    private BasicRiskEvaluator riskEvaluator;
    private final DecisionLogger logger = new DecisionLogger(); // prints to console

    @BeforeEach
    void setUp() {
        config = new RoutingConfig();
        providerA = new ProviderA();
        providerB = new ProviderB();
        engine = new DefaultRoutingEngine(standardRules(config), List.of(providerA, providerB), config);
        riskEvaluator = new BasicRiskEvaluator(config, new InMemoryTransactionHistory());
    }

    private RouteDecision run(Transaction transaction) {
        RouteDecision decision = engine.route(transaction);
        RiskLevel risk = riskEvaluator.evaluate(transaction);
        logger.log(transaction, decision, risk);
        return decision;
    }

    @Test
    void scenario1_lowAmountGoesToProviderA() {
        RouteDecision decision = run(tx("300.00", "FNB"));

        assertEquals("PROVIDER_A", decision.getSelectedProvider().getId());
        assertFalse(decision.isFallbackUsed());
        assertEquals(List.of("BankSupportRule:MATCH", "AmountRule-SMALL:MATCH", "AmountRule-LARGE:NO_MATCH"),
                decision.getAppliedRules());
    }

    @Test
    void scenario2_unsupportedBankHasNoProviderAndNoFallback() {
        RouteDecision decision = run(tx("300.00", "TYME"));

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("not supported"));
        assertTrue(decision.getReason().contains("TYME"));
        assertEquals(List.of("BankSupportRule:NO_MATCH"), decision.getAppliedRules());
    }

    @Test
    void scenario3_providerDownEngagesFallback() {
        providerA.setAvailable(false);

        RouteDecision decision = run(tx("300.00", "FNB"));

        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("PROVIDER_A is unavailable"));
        assertTrue(decision.getAppliedRules().contains("FallbackRule:MATCH"));
    }
}