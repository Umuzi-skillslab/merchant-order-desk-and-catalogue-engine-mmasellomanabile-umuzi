package com.paynestsystem.providers;

import com.paynestsystem.domain.Transaction;


public abstract class BasePaymentProvider implements PaymentProvider {

    private final String id;
    private final String name;
    private volatile boolean available = true;

    protected BasePaymentProvider(String id, String name) {
        this.id = id;
        this.name = name;
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    @Override
    public boolean process(Transaction transaction) {
        if (!available) {
            throw new ProviderUnavailableException(id);
        }
        return true;
    }
}