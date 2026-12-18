package ru.practice.monitor.monitor;

import java.time.Instant;

public record Monitor__Check(long id, long applicationId, Instant checkedAt, String status,
                             String reason, Integer httpStatus, long durationMs) {}
