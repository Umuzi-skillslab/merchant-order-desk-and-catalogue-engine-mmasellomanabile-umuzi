package com.paynestsystem.reliability;

/**
 * The same idempotency key arrived with a DIFFERENT payment (another amount or bank).
 * That is a bug upstream, not a retry, so we refuse instead of quietly replaying the
 * old outcome for a payment that was never made.
 */
public class IdempotencyConflictException extends RuntimeException {

    private final String idempotencyKey;

    public IdempotencyConflictException(String idempotencyKey) {
        super("Idempotency key '" + idempotencyKey
                + "' was already used for a different payment (amount or bank differs)");
        this.idempotencyKey = idempotencyKey;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }
}
