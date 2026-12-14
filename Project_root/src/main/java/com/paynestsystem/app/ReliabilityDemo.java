package com.paynestsystem.app;

import com.paynestsystem.config.RoutingConfig;
import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.persistence.jdbc.H2TransactionRecordStore;
import com.paynestsystem.providers.ProviderA;
import com.paynestsystem.providers.ProviderB;
import com.paynestsystem.reliability.PipelinePolicy;
import com.paynestsystem.reliability.PipelineResult;
import com.paynestsystem.reliability.ReliableTransactionPipeline;
import com.paynestsystem.reporting.ReportGenerator;
import com.paynestsystem.risk.BasicRiskEvaluator;
import com.paynestsystem.risk.InMemoryTransactionHistory;
import com.paynestsystem.routing.DefaultRoutingEngine;
import com.paynestsystem.rules.StandardRules;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Capstone 5 demonstration. Sends five payments through the reliable pipeline into
 * the H2 file ./data/paynest.mv.db and prints the stand-up report.
 *
 * Run it TWICE without deleting data/: the second run replays the same five keys
 * ("duplicate"), posts nothing new, and the report does not change. Delete the data
 * folder to start again from an empty database.
 *
 * Run: mvn compile exec:java@reliability-demo
 */
public class ReliabilityDemo {

    public static void main(String[] args) {
        TransactionRecordStore store = new H2TransactionRecordStore(H2TransactionRecordStore.DEFAULT_URL);

        RoutingConfig config = new RoutingConfig();
        ReliableTransactionPipeline pipeline = new ReliableTransactionPipeline(
                new DefaultRoutingEngine(StandardRules.create(config),
                        List.of(new ProviderA(), new ProviderB()), config),
                new BasicRiskEvaluator(config, new InMemoryTransactionHistory()),
                store,
                PipelinePolicy.standard(),
                Clock.systemUTC(),
                System.out::println);

        String[][] payments = {
                {"demo-001", "300.00", "FNB"},
                {"demo-002", "450.50", "ABSA"},
                {"demo-003", "25000.00", "FNB"},
                {"demo-004", "120.00", "TYME"},
                {"demo-005", "8000.00", "CAPITEC"}
        };

        System.out.println("--- Sending payments ---");
        for (String[] p : payments) {
            Transaction transaction = new Transaction(new BigDecimal(p[1]), p[2], Instant.now());
            PipelineResult result = pipeline.process(p[0], transaction);
            System.out.println(p[0] + " -> " + result.status()
                    + (result.duplicate() ? "  (duplicate: replayed from the database)" : "  (new)"));
        }

        System.out.println();
        System.out.println(new ReportGenerator(store).generate().toStandUpText());
    }
}
