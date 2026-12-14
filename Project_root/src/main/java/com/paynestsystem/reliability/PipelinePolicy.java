package com.paynestsystem.reliability;

/**
 * The two decisions the pipeline needs from the business, kept in one place.
 *
 * @param executeProvider true: call the chosen provider and finish COMPLETED or FAILED.
 *                        false: stop at ROUTED (decision recorded, no money moves).
 * @param rejectHighRisk  true: a HIGH risk assessment ends the attempt as FAILED
 *                        ("rejected by risk policy") before any provider is called.
 */
public record PipelinePolicy(boolean executeProvider, boolean rejectHighRisk) {

    /** Normal operation: call the provider, record the risk level but do not block on it. */
    public static PipelinePolicy standard() {
        return new PipelinePolicy(true, false);
    }

    /** Like standard, but HIGH risk payments are rejected before the provider is called. */
    public static PipelinePolicy strict() {
        return new PipelinePolicy(true, true);
    }

    /** Decide and record only: never call a provider. */
    public static PipelinePolicy routeOnly() {
        return new PipelinePolicy(false, false);
    }
}
