package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;

/**
 * A payment processor (rail) that transactions can be routed to.
 */
public interface PaymentProvider {

    /** Stable identifier used in RoutingConfig (e.g. "PROVIDER_A"). */
    String getId();

    /** Human-readable name used in reasons and logs. */
    String getName();

    /**
     * Attempts to process the transaction.
     *
     * @return true if processing succeeded
     * @throws ProviderUnavailableException if the provider is currently down
     */
    boolean process(Transaction transaction);

    /** @return true if this provider is currently available for routing */
    boolean isAvailable();
}