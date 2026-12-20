package com.deskbridge.backend.scheduler;

import java.util.Set;
import com.deskbridge.backend.config.DeskBridgeProperties;
import com.deskbridge.backend.model.User;
import com.deskbridge.backend.model.UserRole;
import com.deskbridge.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final DeskBridgeProperties properties;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrap(
            DeskBridgeProperties properties,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = properties.getAdmin().getBootstrapEmail();
        String password = properties.getAdmin().getBootstrapPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        userRepository.findByEmailIgnoreCase(email.trim()).ifPresentOrElse(existing -> {
            if (!existing.getRoles().contains(UserRole.ADMIN)) {
                existing.getRoles().add(UserRole.ADMIN);
                userRepository.save(existing);
                log.info("Granted ADMIN role to existing bootstrap user");
            }
        }, () -> {
            User admin = new User();
            admin.setEmail(email.trim().toLowerCase());
            admin.setDisplayName("Admin");
            admin.setPasswordHash(passwordEncoder.encode(password));
            admin.setRoles(Set.of(UserRole.ADMIN, UserRole.USER));
            userRepository.save(admin);
            log.info("Created bootstrap admin user");
        });
    }
}
