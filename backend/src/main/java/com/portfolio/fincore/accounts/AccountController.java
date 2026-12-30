package com.portfolio.fincore.accounts;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AccountController {
    private final AccountService accounts;
    private final AccountOpeningService opening;

    AccountController(AccountService accounts, AccountOpeningService opening) {
        this.opening = opening;
        this.accounts = accounts;
    }

    record Opening(@jakarta.validation.constraints.NotNull @jakarta.validation.constraints.Pattern(regexp = "INR") String currency) {}

    @org.springframework.web.bind.annotation.PostMapping("/api/accounts")
    @SecurityRequirement(name = "bearerAuth")
    ResponseEntity<AccountSummary> open(@AuthenticationPrincipal Jwt caller,
        @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody Opening request) {
        return ResponseEntity.status(201).body(opening.open(UUID.fromString(caller.getSubject())));
    }

    @GetMapping("/api/accounts/me")
    @SecurityRequirement(name = "bearerAuth")
    ResponseEntity<List<AccountSummary>> mine(@AuthenticationPrincipal Jwt caller) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(accounts.listOwnedAccounts(UUID.fromString(caller.getSubject())));
    }
}
