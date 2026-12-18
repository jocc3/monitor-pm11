package ru.practice.monitor.application;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class Application__Controller {
    private final Application__Store application__store;

    public Application__Controller(Application__Store application__store) {
        this.application__store = application__store;
    }

    public record Application__Request(@NotBlank @Size(max = 100) String name,
                                       @NotBlank @Size(max = 2048) String healthUrl) {}

    @PostMapping(value = "/api/admin/apps", consumes = "application/json")
    public ResponseEntity<Application__Entry> application__create(@Valid @RequestBody Application__Request application__request) {
        URI application__uri;
        try {
            application__uri = URI.create(application__request.healthUrl());
        } catch (IllegalArgumentException application__error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid healthUrl");
        }
        if (!("http".equals(application__uri.getScheme()) || "https".equals(application__uri.getScheme()))
                || application__uri.getHost() == null || application__uri.getUserInfo() != null
                || application__uri.getFragment() != null || application__uri.getQuery() != null
                || !"/actuator/health".equals(application__uri.getRawPath())
                || application__uri.getRawAuthority().endsWith(":")
                || application__uri.getRawAuthority().contains("%")
                || application__uri.getRawAuthority().matches(".*:[0-9]{6,}")
                || application__uri.getPort() > 65535 || application__uri.getPort() == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use an HTTP(S) URL ending in /actuator/health");
        }
        Application__Entry application__entry = application__store.application__create(
                application__request.name().strip(), application__uri.toASCIIString());
        return ResponseEntity.created(URI.create("/api/apps/" + application__entry.id())).body(application__entry);
    }

    @GetMapping("/api/apps")
    public List<Application__Entry> application__list() {
        return application__store.application__list();
    }

    @GetMapping("/api/apps/{id}")
    public Application__Entry application__get(@PathVariable("id") long application__id) {
        return application__store.application__find(application__id);
    }
}
