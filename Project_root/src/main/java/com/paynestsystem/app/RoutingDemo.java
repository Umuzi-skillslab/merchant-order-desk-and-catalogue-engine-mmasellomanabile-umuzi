package com.paynestsystem.app;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.routing.DecisionLogger;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.routing.RoutingService;
import com.paynestsystem.rules.StandardRules;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Capstone 4 demonstration: wires config, rules, providers, risk and logger,
 * then runs the three required scenarios and prints one audit line each.
 *
 * Run: mvn compile exec:java -Dexec.mainClass=com.paynestsystem.app.RoutingDemo
 */
public class RoutingDemo {

    private static final Instant T0 = Instant.parse("2026-11-30T10:00:00Z");

    public static void main(String[] args) {
        RoutingConfig config = new RoutingConfig();
        ProviderA providerA = new ProviderA();
        ProviderB providerB = new ProviderB();

        RoutingService service = new RoutingService(
                new DefaultRoutingEngine(StandardRules.create(config), List.of(providerA, providerB), config),
                new BasicRiskEvaluator(config, new InMemoryTransactionHistory()),
                new DecisionLogger());

        System.out.println("Scenario 1: low amount, both providers up");
        service.handle(new Transaction(new BigDecimal("300.00"), "FNB", T0));

        System.out.println("Scenario 2: unsupported bank");
        service.handle(new Transaction(new BigDecimal("300.00"), "TYME", T0.plusSeconds(60)));

        System.out.println("Scenario 3: Provider A down, fallback engages");
        providerA.setAvailable(false);
        service.handle(new Transaction(new BigDecimal("300.00"), "FNB", T0.plusSeconds(120)));
    }
}
