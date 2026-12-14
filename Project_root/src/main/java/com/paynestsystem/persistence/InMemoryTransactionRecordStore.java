package com.paynestsystem.persistence;

import com.paynestsystem.reliability.TransactionRecord;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Keeps records in memory. Good for tests and demos; everything is lost on restart,
 * which is exactly why the H2 store exists. It still behaves like a database:
 * keys are unique and callers only ever receive copies.
 */
public class InMemoryTransactionRecordStore implements TransactionRecordStore {

    private final Map<String, TransactionRecord> byId = new LinkedHashMap<>();

    @Override
    public synchronized void save(TransactionRecord record) {
        Objects.requireNonNull(record, "record is required");
        
                if (record.getTransaction().getAmount().stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Amount has more than 2 decimal places");
        }
        if (byId.containsKey(record.getId())) {
            throw new IllegalArgumentException("Record id already saved: " + record.getId());
        }
        boolean keyTaken = byId.values().stream()
                .anyMatch(r -> r.getIdempotencyKey().equals(record.getIdempotencyKey()));
        if (keyTaken) {
            throw new DuplicateIdempotencyKeyException(record.getIdempotencyKey());
        }
        byId.put(record.getId(), copy(record));
    }

    @Override
    public synchronized void update(TransactionRecord record) {
        Objects.requireNonNull(record, "record is required");
        TransactionRecord existing = byId.get(record.getId());
        if (existing == null) {
            throw new IllegalArgumentException("Cannot update unknown record: " + record.getId());
        }
        if (!existing.getIdempotencyKey().equals(record.getIdempotencyKey())) {
            throw new IllegalArgumentException("The idempotency key of a record can never change");
        }
        if (existing.getStatus().isFinal()) {
            throw new IllegalStateException(
                    "Record " + record.getId() + " is already " + existing.getStatus() + " and cannot change");
        }
        byId.put(record.getId(), copy(record));
    }

    @Override
    public synchronized Optional<TransactionRecord> findById(String id) {
        return Optional.ofNullable(byId.get(id)).map(InMemoryTransactionRecordStore::copy);
    }

    @Override
    public synchronized Optional<TransactionRecord> findByIdempotencyKey(String idempotencyKey) {
        return byId.values().stream()
                .filter(r -> r.getIdempotencyKey().equals(idempotencyKey))
                .findFirst()
                .map(InMemoryTransactionRecordStore::copy);
    }

    @Override
    public synchronized List<TransactionRecord> findAll() {
        List<TransactionRecord> all = new ArrayList<>();
        for (TransactionRecord r : byId.values()) {
            all.add(copy(r));
        }
        all.sort(Comparator.comparing(TransactionRecord::getCreatedAt));
        return all;
    }

    private static TransactionRecord copy(TransactionRecord r) {
        return TransactionRecord.restore(r.getId(), r.getIdempotencyKey(), r.getTransaction(),
                r.getStatus(), r.getProviderId(), r.getRoutingSummary(), r.getRiskLevel(),
                r.getRiskSummary(), r.getFailureReason(), r.getCreatedAt(), r.getUpdatedAt());
    }
}