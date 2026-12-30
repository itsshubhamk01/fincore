package com.portfolio.fincore.transfers;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@SecurityRequirement(name = "bearerAuth")
class TransferController {
    private final TransferService transfers;

    TransferController(TransferService transfers) {
        this.transfers = transfers;
    }

    @PostMapping("/api/transfers")
    ResponseEntity<TransferView> create(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") String key,
                        @Valid @RequestBody TransferRequest request) {
        validateKey(key);
        return reply(transfers.create(UUID.fromString(jwt.getSubject()), key, request));
    }

    record Reversal(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 300) String reason) {}

    @PostMapping("/api/admin/transfers/{id}/reverse")
    ResponseEntity<TransferView> reverse(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
        @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Reversal request) {
        validateKey(key);
        return reply(transfers.reverse(UUID.fromString(jwt.getSubject()), key, id, request.reason()));
    }

    private void validateKey(String key) {
        if (!key.matches("[A-Za-z0-9_.:-]{1,100}")) {
            throw TransferService.invalid("Supply an idempotency key of 1 to 100 allowed characters.");
        }
    }

    private ResponseEntity<TransferView> reply(TransferService.Creation result) {
        return ResponseEntity.status(result.replay() ? HttpStatus.OK : HttpStatus.CREATED).body(result.transfer());
    }

    @GetMapping("/api/transfers/{id}")
    TransferView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        var roles = jwt.getClaimAsStringList("roles");
        boolean reviewer = roles != null && (roles.contains("ADMIN") || roles.contains("REVIEWER"));
        return transfers.get(id, UUID.fromString(jwt.getSubject()), reviewer);
    }

    @GetMapping("/api/accounts/{id}/transactions")
    TransferService.Statement statement(
        @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate through) {
        return transfers.statement(id, UUID.fromString(jwt.getSubject()), page, size, from, through);
    }
}
