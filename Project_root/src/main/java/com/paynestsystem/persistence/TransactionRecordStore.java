package com.paynestsystem.persistence;

import com.paynestsystem.reliability.TransactionRecord;

import java.util.List;
import java.util.Optional;

/**
 * The filing cabinet for payment attempts. The pipeline only talks to this
 * interface, so it does not care whether the records live in memory or in H2.
 *
 * Rules every implementation must follow (see TransactionRecordStoreContract):
 *  - idempotency keys are unique: a second save with the same key is rejected;
 *  - what you get back is a snapshot: changing it does nothing until update();
 *  - update() saves the changed status and details of a record that already exists.
 */
public interface TransactionRecordStore {

    /** Saves a new record. @throws DuplicateIdempotencyKeyException if the key is already used */
    void save(TransactionRecord record);

    /** Saves the changes (status, routing, risk, failure reason) of an existing record. */
    void update(TransactionRecord record);

    Optional<TransactionRecord> findById(String id);

    Optional<TransactionRecord> findByIdempotencyKey(String idempotencyKey);

    /** Every saved record, oldest first. */
    List<TransactionRecord> findAll();
}
