package com.paynestsystem.persistence;

/** Runs the shared store rulebook against the in-memory store. */
class InMemoryTransactionRecordStoreTest extends TransactionRecordStoreContract {

    @Override
    TransactionRecordStore newStore() {
        return new InMemoryTransactionRecordStore();
    }
}
