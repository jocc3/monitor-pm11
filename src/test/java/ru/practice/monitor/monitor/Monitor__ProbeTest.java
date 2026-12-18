package ru.practice.monitor.monitor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;

class Monitor__ProbeTest {
    private HttpServer monitor__server;
    private ExecutorService monitor__executor;
    private Monitor__Probe monitor__probe;

    @BeforeEach
    void monitor__start() throws Exception {
        monitor__server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        monitor__executor = Executors.newCachedThreadPool();
        monitor__server.setExecutor(monitor__executor);
        monitor__probe = new Monitor__Probe(new ObjectMapper(), 500);
        monitor__server.start();
    }

    @AfterEach
    void monitor__stop() {
        monitor__server.stop(0);
        monitor__executor.shutdownNow();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "200|{\"status\":\"UP\"}|UP|OK",
            "200|{\"status\":\"UP\",\"components\":{}}|UP|OK",
            "200|{\"status\":\"DOWN\"}|DOWN|REPORTED_DOWN",
            "503|{\"status\":\"DOWN\"}|DOWN|REPORTED_DOWN",
            "500|{\"status\":\"UP\"}|DOWN|HTTP_ERROR",
            "404|missing|DOWN|HTTP_ERROR",
            "302|{\"status\":\"UP\"}|DOWN|HTTP_ERROR",
            "200|broken|DOWN|INVALID_RESPONSE",
            "200|{\"status\":\"UP\"} garbage|DOWN|INVALID_RESPONSE",
            "200|{}|DOWN|INVALID_RESPONSE",
            "200|null|DOWN|INVALID_RESPONSE",
            "200|{\"status\":\"UNKNOWN\"}|DOWN|INVALID_RESPONSE"
    })
    void monitor__classifies(int monitor__code, String monitor__body, String monitor__status, String monitor__reason) {
        monitor__server.createContext("/actuator/health", monitor__exchange -> {
            byte[] monitor__bytes = monitor__body.getBytes(StandardCharsets.UTF_8);
            monitor__exchange.sendResponseHeaders(monitor__code, monitor__bytes.length);
            try (var monitor__output = monitor__exchange.getResponseBody()) {
                monitor__output.write(monitor__bytes);
            }
        });
        var monitor__result = monitor__probe.monitor__poll(monitor__url());
        assertThat(monitor__result.status()).isEqualTo(monitor__status);
        assertThat(monitor__result.reason()).isEqualTo(monitor__reason);
        assertThat(monitor__result.httpStatus()).isEqualTo(monitor__code);
        assertThat(monitor__result.durationMs()).isNotNegative();
    }

    @Test
    void monitor__timeout() {
        monitor__server.createContext("/actuator/health", monitor__exchange -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException monitor__error) {
                Thread.currentThread().interrupt();
            } finally {
                monitor__exchange.close();
            }
        });
        assertThat(monitor__probe.monitor__poll(monitor__url()).reason()).isEqualTo("TIMEOUT");
    }

    @Test
    void monitor__connectionError() throws Exception {
        int monitor__port;
        try (ServerSocket monitor__socket = new ServerSocket(0)) {
            monitor__port = monitor__socket.getLocalPort();
        }
        assertThat(monitor__probe.monitor__poll("http://127.0.0.1:" + monitor__port + "/actuator/health").reason())
                .isEqualTo("CONNECTION_ERROR");
    }

    private String monitor__url() {
        return "http://127.0.0.1:" + monitor__server.getAddress().getPort() + "/actuator/health";
    }
}
