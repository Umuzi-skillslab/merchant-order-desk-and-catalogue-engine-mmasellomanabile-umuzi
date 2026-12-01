package com.paynestsystem.providers;

/**
 * Simulated Provider A (assumed cheaper rail, suited to small payments).
 */
public class ProviderA extends BasePaymentProvider {

    public static final String ID = "PROVIDER_A";

    public ProviderA() {
        super(ID, "Provider A");
    }
}
