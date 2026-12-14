package com.paynestsystem.persistence.jdbc;

import com.paynestsystem.domain.Transaction;
import com.paynestsystem.persistence.DuplicateIdempotencyKeyException;
import com.paynestsystem.persistence.PersistenceException;
import com.paynestsystem.persistence.TransactionRecordStore;
import com.paynestsystem.reliability.TransactionRecord;
import com.paynestsystem.reliability.TransactionStatus;
import com.paynestsystem.risk.RiskLevel;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Saves payment attempts in an H2 database file, so they survive a restart.
 *
 * Each operation opens its own short connection and closes it again. That keeps the
 * code simple and means the database file is released between calls (tests can delete it).
 * Every statement runs on its own and is committed straight away (auto-commit).
 */
public class H2TransactionRecordStore implements TransactionRecordStore {

    /** Default local file: ./data/paynest.mv.db (the data/ folder is gitignored). */
    public static final String DEFAULT_URL = "jdbc:h2:file:./data/paynest";

    private static final String UNIQUE_VIOLATION = "23505";
    private static final int MAX_TEXT = 4000;

    private static final String COLUMNS = "id, idempotency_key, amount, bank, transaction_time, status, "
            + "provider_id, routing_summary, risk_level, risk_summary, failure_reason, created_at, updated_at";

    private final String jdbcUrl;

    /** Opens the database at this URL and creates the tables if they are not there yet. */
    public H2TransactionRecordStore(String jdbcUrl) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl is required");
        try (Connection connection = open()) {
            H2Schema.apply(connection);
        } catch (SQLException e) {
            throw new PersistenceException("Could not prepare the database at " + jdbcUrl, e);
        }
    }

    /** Builds a file URL from a path WITHOUT the .mv.db ending, e.g. data/paynest. */
    public static String fileUrl(Path basePath) {
        return "jdbc:h2:file:" + basePath.toAbsolutePath().toString().replace('\\', '/');
    }

    @Override
    public void save(TransactionRecord record) {
        Objects.requireNonNull(record, "record is required");
        requireWholeCents(record.getTransaction().getAmount());
        String sql = "INSERT INTO transaction_record (" + COLUMNS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, record.getId());
            ps.setString(i++, record.getIdempotencyKey());
            ps.setBigDecimal(i++, record.getTransaction().getAmount());
            ps.setString(i++, record.getTransaction().getBank());
            ps.setObject(i++, toDb(record.getTransaction().getTimestamp()));
            ps.setString(i++, record.getStatus().name());
            ps.setString(i++, record.getProviderId());
            ps.setString(i++, limit(record.getRoutingSummary()));
            ps.setString(i++, record.getRiskLevel() == null ? null : record.getRiskLevel().name());
            ps.setString(i++, limit(record.getRiskSummary()));
            ps.setString(i++, limit(record.getFailureReason()));
            ps.setObject(i++, toDb(record.getCreatedAt()));
            ps.setObject(i, toDb(record.getUpdatedAt()));
            ps.executeUpdate();
        } catch (SQLException e) {
            if (UNIQUE_VIOLATION.equals(e.getSQLState())) {
                // Either the key or the id clashed. Look the key up to tell which.
                if (findByIdempotencyKey(record.getIdempotencyKey()).isPresent()) {
                    throw new DuplicateIdempotencyKeyException(record.getIdempotencyKey());
                }
                throw new IllegalArgumentException("Record id already saved: " + record.getId());
            }
            throw new PersistenceException("Could not save record " + record.getId(), e);
        }
    }

    @Override
    public void update(TransactionRecord record) {
        Objects.requireNonNull(record, "record is required");
        String sql = "UPDATE transaction_record SET status = ?, provider_id = ?, routing_summary = ?, "
                + "risk_level = ?, risk_summary = ?, failure_reason = ?, updated_at = ? "
                + "WHERE id = ? AND idempotency_key = ? AND status IN ('PENDING', 'ROUTED')";
        int changed;
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, record.getStatus().name());
            ps.setString(i++, record.getProviderId());
            ps.setString(i++, limit(record.getRoutingSummary()));
            ps.setString(i++, record.getRiskLevel() == null ? null : record.getRiskLevel().name());
            ps.setString(i++, limit(record.getRiskSummary()));
            ps.setString(i++, limit(record.getFailureReason()));
            ps.setObject(i++, toDb(record.getUpdatedAt()));
            ps.setString(i++, record.getId());
            ps.setString(i, record.getIdempotencyKey());
            changed = ps.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Could not update record " + record.getId(), e);
        }
        if (changed == 0) {
            TransactionRecord saved = findById(record.getId()).orElseThrow(() ->
        new IllegalArgumentException("Cannot update unknown record: " + record.getId()));
        if (saved.getStatus().isFinal()) {
        throw new IllegalStateException(
            "Record " + record.getId() + " is already " + saved.getStatus() + " and cannot change");
            }
            throw new IllegalArgumentException("The idempotency key of a record can never change");
        }
    }

    @Override
    public Optional<TransactionRecord> findById(String id) {
        return findOne("SELECT " + COLUMNS + " FROM transaction_record WHERE id = ?", id);
    }

    @Override
    public Optional<TransactionRecord> findByIdempotencyKey(String idempotencyKey) {
        return findOne("SELECT " + COLUMNS + " FROM transaction_record WHERE idempotency_key = ?", idempotencyKey);
    }

    @Override
    public List<TransactionRecord> findAll() {
        String sql = "SELECT " + COLUMNS + " FROM transaction_record ORDER BY created_at, id";
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            List<TransactionRecord> all = new ArrayList<>();
            while (rs.next()) {
                all.add(map(rs));
            }
            return all;
        } catch (SQLException e) {
            throw new PersistenceException("Could not read records", e);
        }
    }

    private Optional<TransactionRecord> findOne(String sql, String value) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, value);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new PersistenceException("Could not read a record", e);
        }
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    private static TransactionRecord map(ResultSet rs) throws SQLException {
        Transaction transaction = new Transaction(
                rs.getBigDecimal("amount"), rs.getString("bank"), fromDb(rs, "transaction_time"));
        String risk = rs.getString("risk_level");
        return TransactionRecord.restore(
                rs.getString("id"),
                rs.getString("idempotency_key"),
                transaction,
                TransactionStatus.valueOf(rs.getString("status")),
                rs.getString("provider_id"),
                rs.getString("routing_summary"),
                risk == null ? null : RiskLevel.valueOf(risk),
                rs.getString("risk_summary"),
                rs.getString("failure_reason"),
                fromDb(rs, "created_at"),
                fromDb(rs, "updated_at"));
    }

    private static OffsetDateTime toDb(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant fromDb(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }

    /** Money is stored as exact cents; refuse to silently round anything finer. */
    private static void requireWholeCents(BigDecimal amount) {
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException(
                    "Amount " + amount.toPlainString() + " has more than 2 decimal places");
        }
    }

    private static String limit(String text) {
        if (text == null || text.length() <= MAX_TEXT) {
            return text;
        }
        return text.substring(0, MAX_TEXT - 3) + "...";
    }
}
