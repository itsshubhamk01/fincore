package com.portfolio.fincore.auth;

import com.portfolio.fincore.common.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
class LoginService {
    private static final Duration LIFETIME = Duration.ofMinutes(20);

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final String issuer;
    private final String unknownUserHash;

    LoginService(UserRepository users, PasswordEncoder passwords, JwtEncoder encoder,
                 @Value("${fincore.jwt.issuer}") String issuer) {
        this.users = users;
        this.passwords = passwords;
        this.encoder = encoder;
        this.issuer = issuer;
        this.unknownUserHash = passwords.encode(UUID.randomUUID().toString());
    }

    LoginResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Use a password of at most 72 UTF-8 bytes.");
        }

        var user = users.findByEmail(request.email().toLowerCase(Locale.ROOT));
        boolean validPassword = passwords.matches(request.password(), user.map(BankUser::passwordHash).orElse(unknownUserHash));
        if (!validPassword || user.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Email or password is incorrect.");
        }

        BankUser account = user.orElseThrow();
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
            .issuer(issuer)
            .subject(account.id().toString())
            .issuedAt(now)
            .expiresAt(now.plus(LIFETIME))
            .claim("roles", java.util.List.of(account.role()))
            .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, LIFETIME.toSeconds(), account.role());
    }
}
