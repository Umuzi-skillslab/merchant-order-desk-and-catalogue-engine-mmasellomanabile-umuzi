package com.paynestsystem.providers;

/**
 * Typed failure: the provider was asked to process a transaction while it was down.
 */
public class ProviderUnavailableException extends RuntimeException {

    private final String providerId;

    public ProviderUnavailableException(String providerId) {
        super("Provider " + providerId + " is unavailable");
        this.providerId = providerId;
    }

    public String getProviderId() {
        return providerId;
    }
}
