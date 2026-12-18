package ru.practice.monitor.statistics;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ru.practice.monitor.application.Application__Store;
import ru.practice.monitor.monitor.Monitor__Check;
import ru.practice.monitor.monitor.Monitor__Store;

@Service
public class Statistics__Service {
    private final Application__Store application__store;
    private final Monitor__Store monitor__store;
    private final Clock statistics__clock;

    public record Statistics__Downtime(Instant from, Instant to, long durationMs, List<String> reasons) {}
    public record Statistics__Result(long applicationId, Instant from, Instant to, long totalMs,
                                     long downtimeMs, double uptimePercent, List<Statistics__Downtime> downtimes) {}

    public Statistics__Service(Application__Store application__store, Monitor__Store monitor__store, Clock statistics__clock) {
        this.application__store = application__store;
        this.monitor__store = monitor__store;
        this.statistics__clock = statistics__clock;
    }

    public Statistics__Result statistics__calculate(long application__id, Instant statistics__from, Instant statistics__to) {
        if (!statistics__from.isBefore(statistics__to) || statistics__to.isAfter(statistics__clock.instant())
                || Duration.between(statistics__from, statistics__to).toMillis() < 1
                || statistics__from.getNano() % 1000000 != 0 || statistics__to.getNano() % 1000000 != 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use millisecond precision and from < to <= now");
        }
        application__store.application__find(application__id);
        List<Monitor__Check> monitor__checks = monitor__store.monitor__window(application__id, statistics__from, statistics__to);
        if (monitor__checks.isEmpty() || monitor__checks.get(0).checkedAt().isAfter(statistics__from)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "No observation at or before from");
        }
        List<Statistics__Downtime> statistics__periods = new ArrayList<>();
        Instant statistics__downFrom = null;
        Set<String> statistics__reasons = new LinkedHashSet<>();
        for (Monitor__Check monitor__check : monitor__checks) {
            Instant statistics__boundary = monitor__check.checkedAt().isBefore(statistics__from)
                    ? statistics__from : monitor__check.checkedAt();
            if ("DOWN".equals(monitor__check.status())) {
                if (statistics__downFrom == null) {
                    statistics__downFrom = statistics__boundary;
                }
                statistics__reasons.add(monitor__check.reason());
            } else if (statistics__downFrom != null) {
                statistics__append(statistics__periods, statistics__downFrom, statistics__boundary, statistics__reasons);
                statistics__downFrom = null;
                statistics__reasons.clear();
            }
        }
        if (statistics__downFrom != null) {
            statistics__append(statistics__periods, statistics__downFrom, statistics__to, statistics__reasons);
        }
        long statistics__total = Duration.between(statistics__from, statistics__to).toMillis();
        long statistics__down = statistics__periods.stream().mapToLong(Statistics__Downtime::durationMs).sum();
        return new Statistics__Result(application__id, statistics__from, statistics__to, statistics__total,
                statistics__down, (statistics__total - statistics__down) * 100.0 / statistics__total, statistics__periods);
    }

    private void statistics__append(List<Statistics__Downtime> statistics__periods, Instant statistics__from,
                                     Instant statistics__to, Set<String> statistics__reasons) {
        if (statistics__from.isBefore(statistics__to)) {
            statistics__periods.add(new Statistics__Downtime(statistics__from, statistics__to,
                    Duration.between(statistics__from, statistics__to).toMillis(), List.copyOf(statistics__reasons)));
        }
    }
}
