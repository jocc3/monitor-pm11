package ru.practice.monitor.statistics;

import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class Statistics__Controller {
    private final Statistics__Service statistics__service;

    public Statistics__Controller(Statistics__Service statistics__service) {
        this.statistics__service = statistics__service;
    }

    @GetMapping("/api/stats/uptime")
    public Statistics__Service.Statistics__Result statistics__uptime(@RequestParam("appId") long application__id,
            @RequestParam("from") Instant statistics__from, @RequestParam("to") Instant statistics__to) {
        return statistics__service.statistics__calculate(application__id, statistics__from, statistics__to);
    }

    @GetMapping("/api/stats/downtimes")
    public List<Statistics__Service.Statistics__Downtime> statistics__downtimes(@RequestParam("appId") long application__id,
            @RequestParam("from") Instant statistics__from, @RequestParam("to") Instant statistics__to) {
        return statistics__service.statistics__calculate(application__id, statistics__from, statistics__to).downtimes();
    }
}
