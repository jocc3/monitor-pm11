package ru.practice.monitor.access;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class Access__Bootstrap implements ApplicationRunner {
    private final JdbcTemplate access__jdbc;
    private final PasswordEncoder access__encoder;
    private final String access__adminName;
    private final String access__adminPassword;
    private final String access__readerName;
    private final String access__readerPassword;

    public Access__Bootstrap(JdbcTemplate access__jdbc, PasswordEncoder access__encoder,
            @Value("${access.admin-name}") String access__adminName,
            @Value("${access.admin-password}") String access__adminPassword,
            @Value("${access.reader-name}") String access__readerName,
            @Value("${access.reader-password}") String access__readerPassword) {
        this.access__jdbc = access__jdbc;
        this.access__encoder = access__encoder;
        this.access__adminName = access__adminName;
        this.access__adminPassword = access__adminPassword;
        this.access__readerName = access__readerName;
        this.access__readerPassword = access__readerPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments access__arguments) {
        if (access__adminName.equals(access__readerName)) {
            throw new IllegalArgumentException("Account names must differ");
        }
        access__create(access__adminName, access__adminPassword, "ROLE_ADMIN");
        access__create(access__readerName, access__readerPassword, "ROLE_READER");
    }

    private void access__create(String access__name, String access__password, String access__role) {
        if (access__name.isBlank() || access__name.length() > 64 || access__password.length() < 12
                || access__password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Use a nonblank username up to 64 characters and a password of 12 to 72 UTF-8 bytes");
        }
        int access__inserted = access__jdbc.update(
                "INSERT INTO access__user(username, password) VALUES (?, ?) ON CONFLICT DO NOTHING",
                access__name, access__encoder.encode(access__password));
        if (access__inserted == 1) {
            access__jdbc.update("INSERT INTO access__role(username, authority) VALUES (?, ?)", access__name, access__role);
        }
    }
}
