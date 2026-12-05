package ru.practice.monitor.monitor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class Monitor__Probe {
    private final ObjectMapper monitor__mapper;
    private final HttpClient monitor__client;
    private final Duration monitor__timeout;

    public record Monitor__Result(String status, String reason, Integer httpStatus, long durationMs) {}

    public Monitor__Probe(ObjectMapper monitor__mapper, @Value("${monitor.timeout-ms}") long monitor__timeoutMs) {
        if (monitor__timeoutMs < 1 || monitor__timeoutMs > 60000) {
            throw new IllegalArgumentException("monitor.timeout-ms must be between 1 and 60000");
        }
        this.monitor__mapper = monitor__mapper;
        monitor__timeout = Duration.ofMillis(monitor__timeoutMs);
        monitor__client = HttpClient.newBuilder().connectTimeout(monitor__timeout)
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    public Monitor__Result monitor__poll(String application__url) {
        long monitor__started = System.nanoTime();
        Integer monitor__httpStatus = null;
        try {
            HttpResponse<String> monitor__response = monitor__client.send(
                    HttpRequest.newBuilder(URI.create(application__url)).timeout(monitor__timeout)
                            .header("Accept", "application/json").GET().build(), HttpResponse.BodyHandlers.ofString());
            monitor__httpStatus = monitor__response.statusCode();
            JsonNode monitor__body;
            try {
                monitor__body = monitor__mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .readTree(monitor__response.body());
            } catch (IOException monitor__error) {
                return monitor__result("DOWN", monitor__httpStatus >= 200 && monitor__httpStatus < 300
                        ? "INVALID_RESPONSE" : "HTTP_ERROR", monitor__httpStatus, monitor__started);
            }
            String monitor__status = monitor__body == null ? "" : monitor__body.path("status").asText("");
            if ("DOWN".equals(monitor__status)) {
                return monitor__result("DOWN", "REPORTED_DOWN", monitor__httpStatus, monitor__started);
            }
            if (monitor__httpStatus < 200 || monitor__httpStatus >= 300) {
                return monitor__result("DOWN", "HTTP_ERROR", monitor__httpStatus, monitor__started);
            }
            return monitor__result("UP".equals(monitor__status) ? "UP" : "DOWN",
                    "UP".equals(monitor__status) ? "OK" : "INVALID_RESPONSE", monitor__httpStatus, monitor__started);
        } catch (HttpTimeoutException monitor__error) {
            return monitor__result("DOWN", "TIMEOUT", monitor__httpStatus, monitor__started);
        } catch (IOException monitor__error) {
            return monitor__result("DOWN", "CONNECTION_ERROR", monitor__httpStatus, monitor__started);
        } catch (InterruptedException monitor__error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Monitoring interrupted", monitor__error);
        }
    }

    private Monitor__Result monitor__result(String monitor__status, String monitor__reason,
                                           Integer monitor__httpStatus, long monitor__started) {
        return new Monitor__Result(monitor__status, monitor__reason, monitor__httpStatus,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - monitor__started));
    }
}
