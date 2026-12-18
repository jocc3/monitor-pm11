package ru.practice.monitor.access;

import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.JdbcUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class Access__Configuration {
    @Bean
    PasswordEncoder access__encoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JdbcUserDetailsManager access__users(DataSource access__source) {
        JdbcUserDetailsManager access__users = new JdbcUserDetailsManager(access__source);
        access__users.setUsersByUsernameQuery("SELECT username, password, enabled FROM access__user WHERE username = ?");
        access__users.setAuthoritiesByUsernameQuery("SELECT username, authority FROM access__role WHERE username = ?");
        return access__users;
    }

    @Bean
    SecurityFilterChain access__filter(HttpSecurity access__http) throws Exception {
        return access__http
                .csrf(access__csrf -> access__csrf.ignoringRequestMatchers("/api/**"))
                .sessionManagement(access__session -> access__session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(access__rules -> access__rules
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/**").hasAnyRole("ADMIN", "READER")
                        .anyRequest().denyAll())
                .httpBasic(Customizer.withDefaults())
                .build();
    }
}
