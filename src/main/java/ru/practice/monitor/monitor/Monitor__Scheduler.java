package ru.practice.monitor.monitor;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import ru.practice.monitor.application.Application__Entry;
import ru.practice.monitor.application.Application__Store;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "monitor.enabled", havingValue = "true", matchIfMissing = true)
public class Monitor__Scheduler {
    private static final Logger monitor__logger = LoggerFactory.getLogger(Monitor__Scheduler.class);
    private final Application__Store application__store;
    private final Monitor__Probe monitor__probe;
    private final Monitor__Store monitor__store;
    private final Clock monitor__clock;

    public Monitor__Scheduler(Application__Store application__store, Monitor__Probe monitor__probe,
                              Monitor__Store monitor__store, Clock monitor__clock) {
        this.application__store = application__store;
        this.monitor__probe = monitor__probe;
        this.monitor__store = monitor__store;
        this.monitor__clock = monitor__clock;
    }

    @Scheduled(cron = "${monitor.cron}", zone = "UTC")
    public void monitor__collect() {
        for (Application__Entry application__entry : application__store.application__list()) {
            try {
                Monitor__Probe.Monitor__Result monitor__result = monitor__probe.monitor__poll(application__entry.healthUrl());
                boolean monitor__saved = monitor__store.monitor__save(application__entry,
                        monitor__clock.instant().truncatedTo(ChronoUnit.MILLIS), monitor__result);
                if (!monitor__saved) {
                    monitor__logger.info("Target changed during check of application {}", application__entry.id());
                }
            } catch (RuntimeException monitor__error) {
                if (Thread.currentThread().isInterrupted()) {
                    return;
                }
                monitor__logger.error("Check could not be stored for application {} ({})", application__entry.id(),
                        monitor__error.getClass().getSimpleName());
            }
        }
    }
}
