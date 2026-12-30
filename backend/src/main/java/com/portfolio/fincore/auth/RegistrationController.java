package com.portfolio.fincore.auth;

import com.portfolio.fincore.common.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
class RegistrationController {
    record Registration(@NotBlank @Email @Size(max = 254) String email,
                        @NotBlank @Size(min = 12, max = 72) String password) {
        @Override public String toString() { return "Registration[redacted]"; }
    }

    record Registered(UUID id, String role) {}

    private final RegistrationService registrations;

    RegistrationController(RegistrationService registrations) { this.registrations = registrations; }

    @PostMapping("/api/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    Registered register(@Valid @RequestBody Registration request) {
        return new Registered(registrations.register(request.email(), request.password()), "CUSTOMER");
    }
}
