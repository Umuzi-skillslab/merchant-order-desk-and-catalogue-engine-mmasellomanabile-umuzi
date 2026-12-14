package com.paynestsystem.reliability;

import com.paynestsystem.persistence.PersistenceException;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.reliability.TransactionRecord;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Test helper: wraps a real store and breaks it on purpose (failure injection).
 * It only misbehaves when told to, so each test can break exactly one thing.
 */
class FlakyStore implements TransactionRecordStore {

    private final TransactionRecordStore real;
    private boolean failSave;
    private int failOnUpdateNumber;   // 1 = the first update call fails; 0 = never
    private boolean hideNextLookup;   // pretend the key is not there once (a lost race)
    private int updateCalls;

    FlakyStore(TransactionRecordStore real) {
        this.real = real;
    }

    FlakyStore failEverySave() {
        this.failSave = true;
        return this;
    }

    FlakyStore failOnUpdateNumber(int n) {
        this.failOnUpdateNumber = n;
        return this;
    }

    FlakyStore hideNextLookup() {
        this.hideNextLookup = true;
        return this;
    }

    @Override
    public void save(TransactionRecord record) {
        if (failSave) {
            throw new PersistenceException("injected: disk full", new SQLException("injected"));
        }
        real.save(record);
    }

    @Override
    public void update(TransactionRecord record) {
        updateCalls++;
        if (failOnUpdateNumber != 0 && updateCalls == failOnUpdateNumber) {
            throw new PersistenceException("injected: connection lost", new SQLException("injected"));
        }
        real.update(record);
    }

    @Override
    public Optional<TransactionRecord> findById(String id) {
        return real.findById(id);
    }

    @Override
    public synchronized Optional<TransactionRecord> findByIdempotencyKey(String key) {
        if (hideNextLookup) {
            hideNextLookup = false;
            return Optional.empty();
        }
        return real.findByIdempotencyKey(key);
    }

    @Override
    public List<TransactionRecord> findAll() {
        return real.findAll();
    }
}
