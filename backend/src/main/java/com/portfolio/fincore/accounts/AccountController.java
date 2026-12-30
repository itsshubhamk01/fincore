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

    AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/api/accounts/me")
    @SecurityRequirement(name = "bearerAuth")
    ResponseEntity<List<AccountSummary>> mine(@AuthenticationPrincipal Jwt caller) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(accounts.listOwnedAccounts(UUID.fromString(caller.getSubject())));
    }
}
