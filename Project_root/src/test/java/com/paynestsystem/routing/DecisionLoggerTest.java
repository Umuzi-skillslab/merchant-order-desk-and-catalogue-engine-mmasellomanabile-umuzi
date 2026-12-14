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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.paynestsystem.routing.RoutingTestSupport.T0;
import static com.paynestsystem.routing.RoutingTestSupport.standardRules;
import static com.paynestsystem.routing.RoutingTestSupport.tx;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The audit line: one line, stable fields, safe against hostile input, risk inputs included. */
class DecisionLoggerTest {

    private RoutingConfig config;
    private DefaultRoutingEngine engine;
    private final List<String> lines = new ArrayList<>();
    private DecisionLogger logger;

    @BeforeEach
    void setUp() {
        config = new RoutingConfig();
        engine = new DefaultRoutingEngine(standardRules(config), List.of(new ProviderA(), new ProviderB()), config);
        logger = new DecisionLogger(lines::add);
    }

    @Test
    void lineHasEveryFieldInAFixedOrder() {
        Transaction t = tx("300.00", "FNB");
        String line = logger.format(t, engine.route(t), RiskLevel.LOW);

        int bank = line.indexOf(" bank=");
        int amount = line.indexOf(" amount=");
        int time = line.indexOf(" time=");
        int provider = line.indexOf(" provider=");
        int fallback = line.indexOf(" fallback=");
        int risk = line.indexOf(" risk=");
        int rules = line.indexOf(" rules=[");
        int reason = line.indexOf(" reason=\"");
        assertTrue(line.startsWith("ROUTE_DECISION"));
        assertTrue(bank < amount && amount < time && time < provider && provider < fallback
                && fallback < risk && risk < rules && rules < reason);
    }

    @Test
    void aMissingRiskLevelIsShownAsNotAvailable() {
        Transaction t = tx("300.00", "FNB");
        assertTrue(logger.format(t, engine.route(t), (RiskLevel) null).contains("risk=N/A"));
    }

    @Test
    void unsupportedBankLineShowsNoProviderAndNoFallback() {
        Transaction t = tx("300.00", "TYME");
        String line = logger.format(t, engine.route(t), RiskLevel.LOW);
        assertTrue(line.contains("provider=NONE"));
        assertTrue(line.contains("fallback=false"));
        assertTrue(line.contains("rules=[BankSupportRule:NO_MATCH]"));
    }

    @Test
    void aQuoteInTheBankCannotBreakOutOfItsField() {
        Transaction t = new Transaction(new BigDecimal("300.00"), "FNB\" provider=PROVIDER_B fallback=false", T0);
        String line = logger.format(t, engine.route(t), RiskLevel.LOW);

        assertTrue(line.contains("bank=\"FNB\\\" PROVIDER=PROVIDER_B FALLBACK=FALSE\""));
        assertTrue(line.contains("provider=NONE"));
    }

    @Test
    void aNewlineInTheBankCannotForgeASecondLogLine() {
        Transaction t = new Transaction(new BigDecimal("300.00"), "FNB\nROUTE_DECISION bank=\"X\" provider=PROVIDER_B", T0);
        String line = logger.format(t, engine.route(t), RiskLevel.LOW);

        assertFalse(line.contains("\n"));
        assertFalse(line.contains("\r"));
    }

    @Test
    void controlCharactersAreReplacedNotPassedThrough() {
        assertEquals("a b", DecisionLogger.clean("a\tb"));
        assertEquals("a\\\"b", DecisionLogger.clean("a\"b"));
        assertEquals("a\\\\b", DecisionLogger.clean("a\\b"));
        assertEquals("", DecisionLogger.clean(null));
    }

    @Test
    void assessmentOverloadAddsTheRiskInputs() {
        BasicRiskEvaluator risk = new BasicRiskEvaluator(config, new InMemoryTransactionHistory());
        Transaction t = tx("25000.00", "FNB");

        logger.log(t, engine.route(t), risk.assess(t));

        assertEquals(1, lines.size());
        String line = lines.get(0);
        assertTrue(line.contains("risk=HIGH"));
        assertTrue(line.contains("riskReason=\"amount 25000.00 -> HIGH"));
        assertTrue(line.contains("1 attempt(s) from FNB"));
    }

    @Test
    void oneDecisionIsExactlyOneLine() {
        Transaction t = tx("300.00", "FNB");
        logger.log(t, engine.route(t), RiskLevel.LOW);
        logger.log(t, engine.route(t), RiskLevel.LOW);
        assertEquals(2, lines.size());
        for (String line : lines) {
            assertFalse(line.contains("\n"));
        }
    }
}
