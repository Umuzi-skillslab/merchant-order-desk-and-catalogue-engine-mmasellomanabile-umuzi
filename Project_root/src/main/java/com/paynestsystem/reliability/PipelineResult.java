package com.paynestsystem.reliability;

/**
 * What process() hands back.
 *
 * @param record    the saved row for this idempotency key (a snapshot)
 * @param duplicate true when this key had been seen before, so nothing new was posted
 *                  and the record is the original outcome replayed
 */
public record PipelineResult(TransactionRecord record, boolean duplicate) {

    public TransactionStatus status() {
        return record.getStatus();
    }

    /** Only a COMPLETED row is a success. FAILED, ROUTED or PENDING never are. */
    public boolean succeeded() {
        return record.getStatus() == TransactionStatus.COMPLETED;
    }
}
