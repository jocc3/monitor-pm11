package ru.practice.monitor;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class Monitor__Application {
    public static void main(String[] monitor__arguments) {
        SpringApplication.run(Monitor__Application.class, monitor__arguments);
    }

    @Bean
    Clock monitor__clock() {
        return Clock.systemUTC();
    }
}
