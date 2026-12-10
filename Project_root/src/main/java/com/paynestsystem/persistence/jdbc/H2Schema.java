package com.paynestsystem.persistence.jdbc;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * The database layout (schema artefact, version 1). Every statement is
 * "IF NOT EXISTS", so applying it to a fresh file builds the tables and applying
 * it again to an existing file changes nothing.
 *
 * Why these constraints:
 *  - PRIMARY KEY(id): one row per attempt.
 *  - UNIQUE(idempotency_key): the database itself refuses a second row for the same
 *    client reference, even if two requests arrive at the same instant.
 *  - CHECK(status ...): a typo or bug can never store a status outside the grammar.
 *  - amount DECIMAL(19,2): exact Rand and cents, never floating point.
 *
 * Why these indexes (the unique key already has its own index):
 *  - status: reports count rows by status.
 *  - created_at: records are listed oldest first and reports can filter by day.
 *
 * Migration notes: v1 is the first version. A later change should be added as a new
 * numbered statement list here, never by editing the CREATE TABLE of an existing file.
 */
public final class H2Schema {

    public static final String CREATE_TRANSACTION_RECORD = """
            CREATE TABLE IF NOT EXISTS transaction_record (
                id               VARCHAR(36)   NOT NULL,
                idempotency_key  VARCHAR(200)  NOT NULL,
                amount           DECIMAL(19,2) NOT NULL,
                bank             VARCHAR(100)  NOT NULL,
                transaction_time TIMESTAMP(9) WITH TIME ZONE NOT NULL,
                status           VARCHAR(20)   NOT NULL,
                provider_id      VARCHAR(50),
                routing_summary  VARCHAR(4000),
                risk_level       VARCHAR(10),
                risk_summary     VARCHAR(4000),
                failure_reason   VARCHAR(4000),
                created_at       TIMESTAMP(9) WITH TIME ZONE NOT NULL,
                updated_at       TIMESTAMP(9) WITH TIME ZONE NOT NULL,
                CONSTRAINT pk_transaction_record PRIMARY KEY (id),
                CONSTRAINT uq_transaction_record_idempotency_key UNIQUE (idempotency_key),
                CONSTRAINT ck_transaction_record_status
                    CHECK (status IN ('PENDING', 'ROUTED', 'COMPLETED', 'FAILED'))
            )
            """;

    public static final String INDEX_STATUS =
            "CREATE INDEX IF NOT EXISTS idx_transaction_record_status ON transaction_record (status)";

    public static final String INDEX_CREATED_AT =
            "CREATE INDEX IF NOT EXISTS idx_transaction_record_created_at ON transaction_record (created_at)";

    /** Everything applied to a database, in order. */
    public static final List<String> DDL = List.of(
            CREATE_TRANSACTION_RECORD, INDEX_STATUS, INDEX_CREATED_AT);

    private H2Schema() {
    }

    public static void apply(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String ddl : DDL) {
                statement.execute(ddl);
            }
        }
    }
}
