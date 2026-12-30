package com.portfolio.fincore.auth;

import com.portfolio.fincore.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class RegistrationService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;

    RegistrationService(JdbcTemplate jdbc, PasswordEncoder passwords) { this.jdbc = jdbc; this.passwords = passwords; }

    UUID register(String email, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Use a password of at most 72 UTF-8 bytes.");
        }
        UUID id = UUID.randomUUID();
        int inserted = jdbc.update("""
            INSERT INTO users (id,email,password_hash,role) VALUES (?,?,?,'CUSTOMER')
            ON CONFLICT (email) DO NOTHING
            """, id, email.toLowerCase(Locale.ROOT), passwords.encode(password));
        if (inserted == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_IN_USE", "That email is already registered.");
        }
        return id;
    }
}
