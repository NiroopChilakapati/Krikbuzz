
package com.krikbuzz.config;

import com.krikbuzz.entity.User;
import com.krikbuzz.enums.Role;
import com.krikbuzz.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminUserInitializer implements CommandLineRunner {

    private static final Logger logger =
            LoggerFactory.getLogger(AdminUserInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminUserInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {

        String name = System.getenv("ADMIN_NAME");
        String email = System.getenv("ADMIN_EMAIL");
        String password = System.getenv("ADMIN_PASSWORD");

        if (name == null || name.isBlank()
                || email == null || email.isBlank()
                || password == null || password.isBlank()) {
            logger.info("Admin initialization skipped. Admin environment variables are not configured.");
            return;
        }

        email = email.trim().toLowerCase();

        if (password.length() < 8) {
            throw new IllegalStateException(
                    "Admin password must contain at least 8 characters.");
        }

        var existingUser = userRepository.findByEmail(email);

        if (existingUser.isPresent()) {
            if (existingUser.get().getRole() == Role.ADMIN) {
                logger.info("Admin account already exists: {}", email);
            } else {
                logger.warn(
                        "The configured admin email already belongs to a FAN account. No changes made.");
            }
            return;
        }

        User admin = new User();
        admin.setName(name.trim());
        admin.setEmail(email);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setRole(Role.ADMIN);

        userRepository.save(admin);

        logger.info("Admin account created successfully: {}", email);
    }
}
