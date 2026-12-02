package com.paynestsystem.routing;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.risk.RiskLevel;
import com.paynestsystem.rules.StandardRules;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.paynestsystem.routing.RoutingTestSupport.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DEMONSTRATION: the three required scenarios, wired end to end through RoutingService
 * (engine + risk evaluator + logger). Each scenario prints its audit line to the console
 * AND asserts the decision, the risk and the exact audit line shown in the README.
 */
class RoutingScenariosTest {

    private static final String RISK_LOW_300_FIRST_ATTEMPT_FNB =
            " riskReason=\"amount 300.00 -> LOW (medium >= 5000.00, high >= 20000.00); "
                    + "1 attempt(s) from FNB in PT10M -> LOW (medium >= 3, high >= 5); higher signal wins: LOW\"";

    private ProviderA providerA;
    private final List<String> auditLines = new ArrayList<>();
    private RoutingService service;

    @BeforeEach
    void setUp() {
        RoutingConfig config = new RoutingConfig();
        providerA = new ProviderA();
        ProviderB providerB = new ProviderB();
        DecisionLogger logger = new DecisionLogger(line -> {
            System.out.println(line);   // visible in the test output
            auditLines.add(line);       // and captured for assertions
        });
        service = new RoutingService(
                new DefaultRoutingEngine(StandardRules.create(config), List.of(providerA, providerB), config),
                new BasicRiskEvaluator(config, new InMemoryTransactionHistory()),
                logger);
    }

    @Test
    void scenario1_lowAmountGoesToProviderA() {
        RoutingService.Result result = service.handle(tx("300.00", "FNB"));
        RouteDecision decision = result.decision();

        assertEquals("PROVIDER_A", decision.getSelectedProvider().getId());
        assertFalse(decision.isFallbackUsed());
        assertEquals(RiskLevel.LOW, result.risk().level());
        assertEquals(List.of("BankSupportRule:MATCH", "AmountRule-SMALL:MATCH", "AmountRule-LARGE:NO_MATCH"),
                decision.getAppliedRules());
        assertEquals(1, auditLines.size());
        assertEquals("ROUTE_DECISION bank=\"FNB\" amount=300.00 time=2026-11-30T10:00:00Z provider=PROVIDER_A "
                        + "fallback=false risk=LOW rules=[BankSupportRule:MATCH, AmountRule-SMALL:MATCH, AmountRule-LARGE:NO_MATCH] "
                        + "reason=\"Routed to PROVIDER_A: matched [AmountRule-SMALL]\""
                        + RISK_LOW_300_FIRST_ATTEMPT_FNB,
                auditLines.get(0));
    }

    @Test
    void scenario2_unsupportedBankHasNoProviderAndNoFallback() {
        RoutingService.Result result = service.handle(tx("300.00", "TYME"));
        RouteDecision decision = result.decision();

        assertNull(decision.getSelectedProvider());
        assertFalse(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("not supported"));
        assertTrue(decision.getReason().contains("TYME"));
        assertEquals(List.of("BankSupportRule:NO_MATCH"), decision.getAppliedRules());
        assertEquals(RiskLevel.LOW, result.risk().level());
        assertEquals("ROUTE_DECISION bank=\"TYME\" amount=300.00 time=2026-11-30T10:00:00Z provider=NONE "
                        + "fallback=false risk=LOW rules=[BankSupportRule:NO_MATCH] "
                        + "reason=\"No provider chosen: bank 'TYME' is not supported by any provider (failed BankSupportRule)\" "
                        + "riskReason=\"amount 300.00 -> LOW (medium >= 5000.00, high >= 20000.00); "
                        + "1 attempt(s) from TYME in PT10M -> LOW (medium >= 3, high >= 5); higher signal wins: LOW\"",
                auditLines.get(0));
    }

    @Test
    void scenario3_providerDownEngagesFallback() {
        providerA.setAvailable(false);

        RoutingService.Result result = service.handle(tx("300.00", "FNB"));
        RouteDecision decision = result.decision();

        assertEquals("PROVIDER_B", decision.getSelectedProvider().getId());
        assertTrue(decision.isFallbackUsed());
        assertTrue(decision.getReason().contains("PROVIDER_A is unavailable"));
        assertTrue(decision.getAppliedRules().contains("FallbackRule:MATCH"));
        assertEquals(RiskLevel.LOW, result.risk().level());
        assertEquals("ROUTE_DECISION bank=\"FNB\" amount=300.00 time=2026-11-30T10:00:00Z provider=PROVIDER_B "
                        + "fallback=true risk=LOW rules=[BankSupportRule:MATCH, AmountRule-SMALL:MATCH, AmountRule-LARGE:NO_MATCH, FallbackRule:MATCH] "
                        + "reason=\"Fallback engaged because PROVIDER_A is unavailable; routed to PROVIDER_B\""
                        + RISK_LOW_300_FIRST_ATTEMPT_FNB,
                auditLines.get(0));
    }

    @Test
    void highAmountIsRoutedAndFlaggedHighRiskInOneLine() {
        RoutingService.Result result = service.handle(tx("25000.00", "FNB"));

        assertEquals("PROVIDER_B", result.decision().getSelectedProvider().getId());
        assertEquals(RiskLevel.HIGH, result.risk().level());
        assertTrue(auditLines.get(0).contains("risk=HIGH"));
    }
}
