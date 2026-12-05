package ru.practice.monitor.monitor;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class Monitor__Store {
    private final JdbcTemplate monitor__jdbc;

    public Monitor__Store(JdbcTemplate monitor__jdbc) {
        this.monitor__jdbc = monitor__jdbc;
    }

    public void monitor__save(long application__id, Instant monitor__time, Monitor__Probe.Monitor__Result monitor__result) {
        monitor__jdbc.update("INSERT INTO monitor__check(application_id, checked_at, status, reason, http_status, duration_ms) VALUES (?, ?, ?, ?, ?, ?)",
                application__id, Timestamp.from(monitor__time), monitor__result.status(), monitor__result.reason(),
                monitor__result.httpStatus(), monitor__result.durationMs());
    }

    public List<Monitor__Check> monitor__window(long application__id, Instant statistics__from, Instant statistics__to) {
        return monitor__jdbc.query("""
                SELECT * FROM (
                  (SELECT * FROM monitor__check WHERE application_id = ? AND checked_at <= ?
                   ORDER BY checked_at DESC, id DESC LIMIT 1)
                  UNION ALL
                  (SELECT * FROM monitor__check WHERE application_id = ? AND checked_at > ? AND checked_at < ?)
                ) monitor__window ORDER BY checked_at, id
                """, this::monitor__map, application__id, Timestamp.from(statistics__from), application__id,
                Timestamp.from(statistics__from), Timestamp.from(statistics__to));
    }

    private Monitor__Check monitor__map(ResultSet monitor__row, int monitor__index) throws SQLException {
        return new Monitor__Check(monitor__row.getLong("id"), monitor__row.getLong("application_id"),
                monitor__row.getTimestamp("checked_at").toInstant(), monitor__row.getString("status"),
                monitor__row.getString("reason"), (Integer) monitor__row.getObject("http_status"),
                monitor__row.getLong("duration_ms"));
    }
}
