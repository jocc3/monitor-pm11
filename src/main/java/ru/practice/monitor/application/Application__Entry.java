package ru.practice.monitor.application;

import java.time.Instant;

public record Application__Entry(long id, String name, String healthUrl, Instant createdAt,
                                 String lastStatus, Instant lastCheckedAt) {}
