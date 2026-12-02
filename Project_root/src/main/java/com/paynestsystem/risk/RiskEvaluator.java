package com.paynestsystem.risk;

import com.paynestsystem.domain.Transaction;

public interface RiskEvaluator {

    /**
     * @param transaction the transaction to assess
     * @return the level plus the inputs that produced it
     */
    RiskAssessment assess(Transaction transaction);

    /**
     * @param transaction the transaction to assess
     * @return assessed risk level only
     */
    default RiskLevel evaluate(Transaction transaction) {
        return assess(transaction).level();
    }
}
