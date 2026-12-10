package com.paynestsystem.persistence;

/**
 * Thrown when a store is asked to save a second record with an idempotency key
 * that is already taken. The store, not the caller, is the final guard, so even
 * two requests arriving at the same moment cannot both be saved.
 */
public class DuplicateIdempotencyKeyException extends RuntimeException {

    private final String idempotencyKey;

    public DuplicateIdempotencyKeyException(String idempotencyKey) {
        super("A record with idempotency key '" + idempotencyKey + "' already exists");
        this.idempotencyKey = idempotencyKey;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
