package com.paynestsystem.providers;

/**
 * Simulated Provider B (assumed broader but pricier rail, suited to larger payments).
 */
public class ProviderB extends BasePaymentProvider {

    public static final String ID = "PROVIDER_B";

    public ProviderB() {
        super(ID, "Provider B");
    }
}
