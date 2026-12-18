package ru.practice.monitor.statistics;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import ru.practice.monitor.application.Application__Store;
import ru.practice.monitor.monitor.Monitor__Check;
import ru.practice.monitor.monitor.Monitor__Store;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Statistics__ServiceTest {
    private final Instant statistics__from = Instant.parse("2026-12-01T10:00:00Z");
    private final Instant statistics__to = statistics__from.plusSeconds(100);
    private Monitor__Store monitor__store;
    private Statistics__Service statistics__service;

    @BeforeEach
    void statistics__setup() {
        monitor__store = mock(Monitor__Store.class);
        statistics__service = new Statistics__Service(mock(Application__Store.class), monitor__store,
                Clock.fixed(statistics__to, ZoneOffset.UTC));
    }

    @Test
    void statistics__clipsAndMerges() {
        when(monitor__store.monitor__window(1, statistics__from, statistics__to)).thenReturn(List.of(
                statistics__check(-10, "DOWN", "REPORTED_DOWN"),
                statistics__check(20, "DOWN", "TIMEOUT"),
                statistics__check(40, "UP", "OK"),
                statistics__check(90, "DOWN", "CONNECTION_ERROR")));
        var statistics__result = statistics__service.statistics__calculate(1, statistics__from, statistics__to);
        assertThat(statistics__result.downtimeMs()).isEqualTo(50000);
        assertThat(statistics__result.uptimePercent()).isEqualTo(50.0);
        assertThat(statistics__result.downtimes()).hasSize(2);
        assertThat(statistics__result.downtimes().get(0).from()).isEqualTo(statistics__from);
        assertThat(statistics__result.downtimes().get(0).reasons()).containsExactly("REPORTED_DOWN", "TIMEOUT");
        assertThat(statistics__result.downtimes().get(1).to()).isEqualTo(statistics__to);
    }

    @Test
    void statistics__allUp() {
        when(monitor__store.monitor__window(1, statistics__from, statistics__to))
                .thenReturn(List.of(statistics__check(0, "UP", "OK")));
        assertThat(statistics__service.statistics__calculate(1, statistics__from, statistics__to).uptimePercent()).isEqualTo(100);
    }

    @Test
    void statistics__allDown() {
        when(monitor__store.monitor__window(1, statistics__from, statistics__to))
                .thenReturn(List.of(statistics__check(0, "DOWN", "HTTP_ERROR")));
        assertThat(statistics__service.statistics__calculate(1, statistics__from, statistics__to).uptimePercent()).isZero();
    }

    @Test
    void statistics__noData() {
        when(monitor__store.monitor__window(1, statistics__from, statistics__to)).thenReturn(List.of());
        assertThatThrownBy(() -> statistics__service.statistics__calculate(1, statistics__from, statistics__to))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        statistics__error -> assertThat(statistics__error.getStatusCode().value()).isEqualTo(422));
    }

    @Test
    void statistics__unknownBeginning() {
        when(monitor__store.monitor__window(1, statistics__from, statistics__to))
                .thenReturn(List.of(statistics__check(1, "UP", "OK")));
        assertThatThrownBy(() -> statistics__service.statistics__calculate(1, statistics__from, statistics__to))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        statistics__error -> assertThat(statistics__error.getStatusCode().value()).isEqualTo(422));
    }

    @Test
    void statistics__invalidRange() {
        assertThatThrownBy(() -> statistics__service.statistics__calculate(1, statistics__to, statistics__from))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> statistics__service.statistics__calculate(1, statistics__from, statistics__from))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> statistics__service.statistics__calculate(1, statistics__from, statistics__to.plusMillis(1)))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> statistics__service.statistics__calculate(1, statistics__from.plusNanos(1), statistics__to))
                .isInstanceOf(ResponseStatusException.class);
    }

    private Monitor__Check statistics__check(long statistics__offset, String monitor__status, String monitor__reason) {
        return new Monitor__Check(1, 1, statistics__from.plusSeconds(statistics__offset), monitor__status, monitor__reason, 200, 1);
    }
}
