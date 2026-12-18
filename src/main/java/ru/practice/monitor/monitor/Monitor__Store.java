package ru.practice.monitor.monitor;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.practice.monitor.application.Application__Entry;

@Repository
public class Monitor__Store {
    private final JdbcTemplate monitor__jdbc;

    public Monitor__Store(JdbcTemplate monitor__jdbc) {
        this.monitor__jdbc = monitor__jdbc;
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public boolean monitor__save(Application__Entry application__entry, Instant monitor__time, Monitor__Probe.Monitor__Result monitor__result) {
        return monitor__jdbc.update("""
                INSERT INTO public.v_checks(application_id, checked_at, status, reason, http_status, duration_ms)
                SELECT id, ?, ?, ?, ?, ? FROM public.v_applications WHERE id = ? AND health_url = ?
                """, Timestamp.from(monitor__time), monitor__result.status(), monitor__result.reason(),
                monitor__result.httpStatus(), monitor__result.durationMs(),
                application__entry.id(), application__entry.healthUrl()) == 1;
    }

    public List<Monitor__Check> monitor__window(long application__id, Instant statistics__from, Instant statistics__to) {
        return monitor__jdbc.query("""
                SELECT * FROM (
                  (SELECT * FROM public.v_checks WHERE application_id = ? AND checked_at <= ?
                   ORDER BY checked_at DESC, id DESC LIMIT 1)
                  UNION ALL
                  (SELECT * FROM public.v_checks WHERE application_id = ? AND checked_at > ? AND checked_at < ?)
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
