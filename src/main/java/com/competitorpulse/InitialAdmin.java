package com.competitorpulse;

import com.competitorpulse.service.UserService;
import java.security.SecureRandom;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Creates the first account when there is none. */
@Component
public class InitialAdmin implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitialAdmin.class);

    private final UserService users;
    private final String email;
    private final String password;

    public InitialAdmin(UserService users, @Value("${pulse.initial-admin.email}") String email,
                        @Value("${pulse.initial-admin.password}") String password) {
        this.users = users;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!users.all().isEmpty()) {
            return;
        }
        if (password.isBlank()) {
            byte[] random = new byte[9];
            new SecureRandom().nextBytes(random);
            String generated = HexFormat.of().formatHex(random);
            users.save(null, "Admin", email, generated);
            log.warn("Created the account {} with password {} (change it after logging in)", email, generated);
        } else {
            users.save(null, "Admin", email, password);
            log.info("Created the account {}", email);
        }
    }
}
