package ru.practice.monitor.application;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Repository
public class Application__Store {
    private final JdbcTemplate application__jdbc;

    public Application__Store(JdbcTemplate application__jdbc) {
        this.application__jdbc = application__jdbc;
    }

    public Application__Entry application__create(String application__name, String application__url) {
        return application__jdbc.queryForObject(
                "INSERT INTO public.v_applications(name, health_url) VALUES (?, ?) RETURNING *",
                this::application__map, application__name, application__url);
    }

    public List<Application__Entry> application__list() {
        return application__jdbc.query("SELECT * FROM public.v_applications ORDER BY id", this::application__map);
    }

    public Application__Entry application__find(long application__id) {
        return application__jdbc.query("SELECT * FROM public.v_applications WHERE id = ?",
                this::application__map, application__id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    }

    private Application__Entry application__map(ResultSet application__row, int application__index) throws SQLException {
        var application__lastCheck = application__row.getTimestamp("last_checked_at");
        return new Application__Entry(application__row.getLong("id"), application__row.getString("name"),
                application__row.getString("health_url"), application__row.getTimestamp("created_at").toInstant(),
                application__row.getString("last_status"),
                application__lastCheck == null ? null : application__lastCheck.toInstant());
    }
}
