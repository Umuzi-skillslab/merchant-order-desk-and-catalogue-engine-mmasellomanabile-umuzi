package com.paynestsystem.persistence;

/** The database could not be reached or a statement failed (wraps the low-level SQLException). */
public class PersistenceException extends RuntimeException {

    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
