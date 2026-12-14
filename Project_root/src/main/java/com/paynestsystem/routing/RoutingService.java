package com.paynestsystem.routing;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.risk.RiskAssessment;
import com.paynestsystem.risk.RiskEvaluator;

import java.util.Objects;

/**
 * The one place that handles a payment attempt end to end:
 * route it, risk-score it, then write one audit line. Order is fixed so every
 * attempt is scored and logged exactly once, before any funds would move.
 */
public class RoutingService {

    /** The outcome of handling one attempt. */
    public record Result(RouteDecision decision, RiskAssessment risk) {
    }

    private final RoutingEngine engine;
    private final RiskEvaluator riskEvaluator;
    private final DecisionLogger logger;

    public RoutingService(RoutingEngine engine, RiskEvaluator riskEvaluator, DecisionLogger logger) {
        this.engine = Objects.requireNonNull(engine, "engine is required");
        this.riskEvaluator = Objects.requireNonNull(riskEvaluator, "riskEvaluator is required");
        this.logger = Objects.requireNonNull(logger, "logger is required");
    }

    public Result handle(Transaction transaction) {
        RouteDecision decision = engine.route(transaction);
        RiskAssessment assessment = riskEvaluator.assess(transaction);
        logger.log(transaction, decision, assessment);
        return new Result(decision, assessment);
    }
}
