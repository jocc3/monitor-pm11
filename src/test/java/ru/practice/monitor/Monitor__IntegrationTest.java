package ru.practice.monitor;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import ru.practice.monitor.application.Application__Entry;
import ru.practice.monitor.application.Application__Store;
import ru.practice.monitor.monitor.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named = "PM11_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "monitor.enabled=false", "access.admin-name=test-admin", "access.admin-password=Test-admin-12345",
        "access.reader-name=test-reader", "access.reader-password=Test-reader-12345"
})
@AutoConfigureMockMvc
@Transactional
class Monitor__IntegrationTest {
    @Autowired private MockMvc api__mvc;
    @Autowired private JdbcTemplate monitor__jdbc;
    @Autowired private Application__Store application__store;
    @Autowired private Monitor__Store monitor__store;
    @Autowired private Monitor__Probe monitor__probe;
    @Autowired private PasswordEncoder access__encoder;

    @DynamicPropertySource
    static void monitor__database(DynamicPropertyRegistry monitor__properties) {
        monitor__properties.add("spring.datasource.url", () -> System.getenv("PM11_TEST_DB_URL"));
        monitor__properties.add("spring.datasource.username", () -> System.getenv().getOrDefault("PM11_TEST_DB_USER", "pp_service"));
        monitor__properties.add("spring.datasource.password", () -> System.getenv().getOrDefault("PM11_TEST_DB_PASSWORD", ""));
    }

    @Test
    void access__rolesAndDatabasePasswords() throws Exception {
        api__mvc.perform(get("/api/apps")).andExpect(status().isUnauthorized());
        api__mvc.perform(get("/api/apps").with(httpBasic("test-reader", "wrong"))).andExpect(status().isUnauthorized());
        api__mvc.perform(get("/api/apps").with(httpBasic("test-reader", "Test-reader-12345"))).andExpect(status().isOk());
        api__mvc.perform(post("/api/admin/apps").with(httpBasic("test-reader", "Test-reader-12345"))
                .contentType("application/json").content("{\"name\":\"forbidden\",\"healthUrl\":\"http://localhost:9000/actuator/health\"}"))
                .andExpect(status().isForbidden());
        String access__hash = monitor__jdbc.queryForObject("SELECT password FROM access__user WHERE username='test-admin'", String.class);
        assertThat(access__hash).isNotEqualTo("Test-admin-12345");
        assertThat(access__encoder.matches("Test-admin-12345", access__hash)).isTrue();
    }

    @Test
    void application__createAndConflict() throws Exception {
        String application__request = "{\"name\":\"demo\",\"healthUrl\":\"http://localhost:9000/actuator/health\"}";
        api__mvc.perform(post("/api/admin/apps").with(httpBasic("test-admin", "Test-admin-12345"))
                        .contentType("application/json").content(application__request))
                .andExpect(status().isCreated()).andExpect(jsonPath("name").value("demo"));
        assertThat(application__store.application__list()).anyMatch(application__entry -> application__entry.name().equals("demo"));
        api__mvc.perform(post("/api/admin/apps").with(httpBasic("test-admin", "Test-admin-12345"))
                        .contentType("application/json").content(application__request))
                .andExpect(status().isConflict());
    }

    @Test
    void application__rejectsBadInput() throws Exception {
        for (String application__request : new String[]{"{}", "{", "{\"name\":\"demo\",\"healthUrl\":\"file:///actuator/health\"}",
                "{\"name\":\"demo\",\"healthUrl\":\"http://user:password@localhost/actuator/health\"}"}) {
            api__mvc.perform(post("/api/admin/apps").with(httpBasic("test-admin", "Test-admin-12345"))
                    .contentType("application/json").content(application__request)).andExpect(status().isBadRequest());
        }
        api__mvc.perform(post("/api/admin/apps").with(httpBasic("test-admin", "Test-admin-12345"))
                .contentType("text/plain").content("{}")).andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void statistics__sqlWindowAndJson() throws Exception {
        var application__entry = application__store.application__create("statistics", "http://localhost:9001/actuator/health");
        long application__id = application__entry.id();
        Instant statistics__from = Instant.parse("2026-01-01T00:00:00Z");
        monitor__store.monitor__save(application__entry, statistics__from.minusSeconds(10), new Monitor__Probe.Monitor__Result("DOWN", "TIMEOUT", null, 3000));
        monitor__store.monitor__save(application__entry, statistics__from.plusSeconds(40), new Monitor__Probe.Monitor__Result("UP", "OK", 200, 1));
        monitor__store.monitor__save(application__entry, statistics__from.plusSeconds(100), new Monitor__Probe.Monitor__Result("DOWN", "REPORTED_DOWN", 503, 1));
        api__mvc.perform(get("/api/stats/uptime").with(httpBasic("test-reader", "Test-reader-12345"))
                        .param("appId", String.valueOf(application__id)).param("from", statistics__from.toString())
                        .param("to", statistics__from.plusSeconds(100).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("uptimePercent").value(60.0))
                .andExpect(jsonPath("downtimeMs").value(40000)).andExpect(jsonPath("downtimes[0].reasons[0]").value("TIMEOUT"));
        api__mvc.perform(get("/api/stats/downtimes").with(httpBasic("test-reader", "Test-reader-12345"))
                        .param("appId", String.valueOf(application__id)).param("from", statistics__from.toString())
                        .param("to", statistics__from.plusSeconds(100).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].durationMs").value(40000));
    }

    @Test
    void application__statusFollowsLatestObservation() throws Exception {
        var application__entry = application__store.application__create("current", "http://localhost:9003/actuator/health");
        long application__id = application__entry.id();
        Instant monitor__time = Instant.parse("2026-01-01T10:00:00Z");
        assertThat(application__store.application__find(application__id).lastStatus()).isNull();
        monitor__store.monitor__save(application__entry, monitor__time, new Monitor__Probe.Monitor__Result("DOWN", "TIMEOUT", null, 3000));
        monitor__store.monitor__save(application__entry, monitor__time.minusSeconds(1), new Monitor__Probe.Monitor__Result("UP", "OK", 200, 1));
        api__mvc.perform(get("/api/apps/" + application__id).with(httpBasic("test-reader", "Test-reader-12345")))
                .andExpect(status().isOk()).andExpect(jsonPath("lastStatus").value("DOWN"))
                .andExpect(jsonPath("lastCheckedAt").value(monitor__time.toString()));
        monitor__store.monitor__save(application__entry, monitor__time, new Monitor__Probe.Monitor__Result("UP", "OK", 200, 3));
        assertThat(application__store.application__find(application__id).lastStatus()).isEqualTo("UP");
    }

    @Test
    void statistics__postgresAndApiAgree() throws Exception {
        var application__entry = application__store.application__create("period", "http://localhost:9004/actuator/health");
        long application__id = application__entry.id();
        Instant statistics__from = Instant.parse("2026-01-01T00:00:00Z");
        Instant statistics__to = statistics__from.plusSeconds(100);
        var monitor__timeout = new Monitor__Probe.Monitor__Result("DOWN", "TIMEOUT", null, 3000);
        var monitor__up = new Monitor__Probe.Monitor__Result("UP", "OK", 200, 1);
        monitor__store.monitor__save(application__entry, statistics__from.minusSeconds(1), monitor__timeout);
        monitor__store.monitor__save(application__entry, statistics__from.plusSeconds(10), monitor__timeout);
        monitor__store.monitor__save(application__entry, statistics__from.plusSeconds(40), monitor__up);
        monitor__store.monitor__save(application__entry, statistics__from.plusSeconds(90), monitor__timeout);
        monitor__store.monitor__save(application__entry, statistics__to, monitor__up);
        var statistics__db = monitor__jdbc.queryForMap("SELECT * FROM public.availability(?, ?, ?)",
                application__id, Timestamp.from(statistics__from), Timestamp.from(statistics__to));
        assertThat(statistics__db).containsEntry("total_ms", 100000L).containsEntry("downtime_ms", 50000L)
                .containsEntry("uptime_percent", 50.0);
        api__mvc.perform(get("/api/stats/uptime").with(httpBasic("test-reader", "Test-reader-12345"))
                        .param("appId", String.valueOf(application__id)).param("from", statistics__from.toString())
                        .param("to", statistics__to.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("uptimePercent").value(statistics__db.get("uptime_percent")))
                .andExpect(jsonPath("downtimeMs").value(50000)).andExpect(jsonPath("downtimes.length()").value(2));
    }

    @Test
    void statistics__errors() throws Exception {
        long application__id = application__store.application__create("empty", "http://localhost:9002/actuator/health").id();
        api__mvc.perform(get("/api/stats/uptime").with(httpBasic("test-reader", "Test-reader-12345"))
                        .param("appId", String.valueOf(application__id)).param("from", "2026-01-01T00:00:00Z").param("to", "2026-01-01T00:01:00Z"))
                .andExpect(status().isUnprocessableEntity());
        api__mvc.perform(get("/api/apps/9223372036854775807").with(httpBasic("test-reader", "Test-reader-12345")))
                .andExpect(status().isNotFound());
        api__mvc.perform(get("/api/stats/uptime").with(httpBasic("test-reader", "Test-reader-12345"))
                        .param("appId", String.valueOf(application__id)).param("from", "bad").param("to", "bad"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void monitor__skipsStaleTarget() {
        var application__current = application__store.application__create("moved", "http://localhost:9010/actuator/health");
        var application__old = new Application__Entry(application__current.id(), "moved",
                "http://localhost:9009/actuator/health", application__current.createdAt(), null, null);
        var application__snapshot = mock(Application__Store.class);
        var monitor__client = mock(Monitor__Probe.class);
        var monitor__time = Instant.parse("2026-01-01T10:00:00Z");
        when(application__snapshot.application__list()).thenReturn(List.of(application__old))
                .thenReturn(List.of(application__current));
        when(monitor__client.monitor__poll(application__old.healthUrl()))
                .thenReturn(new Monitor__Probe.Monitor__Result("DOWN", "TIMEOUT", null, 3000));
        when(monitor__client.monitor__poll(application__current.healthUrl()))
                .thenReturn(new Monitor__Probe.Monitor__Result("UP", "OK", 200, 1));
        var monitor__scheduler = new Monitor__Scheduler(application__snapshot, monitor__client, monitor__store,
                Clock.fixed(monitor__time, ZoneOffset.UTC));
        monitor__scheduler.monitor__collect();
        assertThat(application__store.application__find(application__current.id()).lastStatus()).isNull();
        monitor__scheduler.monitor__collect();
        var monitor__history = monitor__store.monitor__window(application__current.id(),
                monitor__time.minusMillis(1), monitor__time.plusMillis(1));
        assertThat(monitor__history).extracting(Monitor__Check::status).containsExactly("UP");
    }

    @Test
    void monitor__pollAndPersist() throws Exception {
        HttpServer monitor__server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        monitor__server.createContext("/actuator/health", monitor__exchange -> {
            byte[] monitor__body = "{\"status\":\"DOWN\"}".getBytes(StandardCharsets.UTF_8);
            monitor__exchange.sendResponseHeaders(503, monitor__body.length);
            try (var monitor__output = monitor__exchange.getResponseBody()) {
                monitor__output.write(monitor__body);
            }
        });
        monitor__server.start();
        try {
            long application__id = application__store.application__create("poll", "http://127.0.0.1:" + monitor__server.getAddress().getPort() + "/actuator/health").id();
            Instant monitor__time = Instant.parse("2026-01-01T00:00:00Z");
            new Monitor__Scheduler(application__store, monitor__probe, monitor__store,
                    Clock.fixed(monitor__time, ZoneOffset.UTC)).monitor__collect();
            var monitor__checks = monitor__store.monitor__window(application__id, monitor__time, monitor__time.plusMillis(1));
            assertThat(monitor__checks).hasSize(1);
            assertThat(monitor__checks.get(0).reason()).isEqualTo("REPORTED_DOWN");
            assertThat(monitor__checks.get(0).httpStatus()).isEqualTo(503);
        } finally {
            monitor__server.stop(0);
        }
    }
}
