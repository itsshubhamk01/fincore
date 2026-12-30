package com.portfolio.fincore.transfers;

import com.portfolio.fincore.common.ApiException;
import com.portfolio.fincore.operations.TransferEvents;
import com.portfolio.fincore.operations.BankMetrics;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TransferService {
    private static final BigDecimal LIMIT = new BigDecimal("99999999999999999.99");
    private final TransferRepository repository;

    private final TransferEvents events;

    private final BankMetrics metrics;

    TransferService(TransferRepository repository, TransferEvents events, BankMetrics metrics) {
        this.repository = repository;
        this.events = events;
        this.metrics = metrics;
    }

    record Creation(TransferView transfer, boolean replay) {}

    @Transactional
    Creation create(UUID caller, String key, TransferRequest request) {
        BigDecimal amount = new BigDecimal(request.amount()).setScale(2);
        if (amount.signum() <= 0 || request.sourceId().equals(request.destinationId())) {
            throw invalid("Use a positive amount and two different accounts.");
        }
        UUID transferId = UUID.randomUUID();
        String hash = fingerprint("transfer|" + request.sourceId() + "|" + request.destinationId()
            + "|" + amount.toPlainString() + "|" + request.currency());
        var replay = reserve(caller, key, hash, transferId);
        if (replay != null) return replay;
        owned(request.sourceId(), caller);
        return execute(caller, key, transferId, request.sourceId(), request.destinationId(), amount, null, null);
    }

    @Transactional
    Creation reverse(UUID caller, String key, UUID originalId, String suppliedReason) {
        String reason = suppliedReason.strip();
        UUID transferId = UUID.randomUUID();
        var replay = reserve(caller, key, fingerprint("reversal|" + originalId + "|" + reason), transferId);
        if (replay != null) return replay;
        var original = repository.lockTransfer(originalId).orElseThrow(TransferService::missing);
        if (!original.status().equals("COMPLETED") || original.reversalOf() != null || repository.hasReversal(originalId)) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_REVERSIBLE", "Only a completed, unreversed original transfer can be reversed.");
        }
        return execute(caller, key, transferId, original.destinationId(), original.sourceId(),
            new BigDecimal(original.amount()), originalId, reason);
    }

    private Creation reserve(UUID caller, String key, String hash, UUID transferId) {
        var previous = repository.reserve(caller, key, hash, transferId);
        if (previous.isEmpty()) return null;
        boolean conflict = !previous.get().hash().equals(hash);
        metrics.duplicate(conflict);
        if (conflict) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "This key already identifies a different request.");
        }
        return new Creation(withEntries(repository.find(previous.get().transferId()).orElseThrow()), true);
    }

    private Creation execute(UUID caller, String key, UUID transferId, UUID sourceId, UUID destinationId,
                             BigDecimal amount, UUID reversalOf, String reason) {
        var locked = repository.lockAccounts(sourceId, destinationId);
        var source = locked.stream().filter(account -> account.id().equals(sourceId)
            && (reversalOf != null || account.owner().equals(caller))).findFirst().orElseThrow(TransferService::missing);
        var destination = locked.stream().filter(account -> account.id().equals(destinationId))
            .findFirst().orElseThrow(TransferService::missing);
        BigDecimal newSource = source.balance().subtract(amount);
        BigDecimal newDestination = destination.balance().add(amount);
        String rejection = null;
        if (!source.status().equals("ACTIVE") || !destination.status().equals("ACTIVE")) {
            rejection = "ACCOUNT_INACTIVE";
        } else if (newSource.signum() < 0) {
            rejection = "INSUFFICIENT_FUNDS";
        } else if (newDestination.compareTo(LIMIT) > 0) {
            rejection = "BALANCE_LIMIT";
        }
        if (reversalOf != null && rejection != null) {
            throw new ApiException(HttpStatus.CONFLICT, rejection, "The source and destination cannot complete this reversal.");
        }
        List<TransferView.Entry> entries = rejection == null ? List.of(
            new TransferView.Entry(source.id(), "DEBIT", amount.toPlainString()),
            new TransferView.Entry(destination.id(), "CREDIT", amount.toPlainString())) : List.of();
        var result = new TransferView(transferId, source.id(), destination.id(), amount.toPlainString(),
            "INR", rejection == null ? "COMPLETED" : "REJECTED", rejection,
            Instant.now().truncatedTo(ChronoUnit.MICROS), reversalOf, entries);
        repository.save(result, caller, key, reason);
        if (rejection == null) {
            if (!repository.balance(source, newSource) || !repository.balance(destination, newDestination)) {
                throw new ApiException(HttpStatus.CONFLICT, "BALANCE_CHANGED", "An account changed during the transfer.");
            }
            entries.forEach(entry -> repository.append(result.transferId(), entry, result.createdAt()));
        }
        String action = reversalOf != null ? "TRANSFER_REVERSED" : "TRANSFER_" + result.status();
        events.record(caller, result.transferId(), action, result.createdAt(), rejection == null);
        if (reversalOf != null) events.record(caller, reversalOf, "REVERSAL_LINKED", result.createdAt(), false);
        return new Creation(result, false);
    }

    @Transactional(readOnly = true)
    TransferView get(UUID id, UUID caller, boolean reviewer) {
        var transfer = repository.find(id).orElseThrow(TransferService::missing);
        if (!reviewer && !isOwner(transfer.sourceId(), caller) && !isOwner(transfer.destinationId(), caller)) {
            throw missing();
        }
        return withEntries(transfer);
    }

    private TransferView withEntries(TransferView transfer) {
        return new TransferView(transfer.transferId(), transfer.sourceId(), transfer.destinationId(),
            transfer.amount(), transfer.currency(), transfer.status(), transfer.rejectionCode(), transfer.createdAt(), transfer.reversalOf(),
            repository.entries(transfer.transferId()));
    }

    record Statement(List<TransferView> items, int page, int size, boolean hasNext) {}

    @Transactional(readOnly = true)
    Statement statement(UUID account, UUID caller, int page, int size, LocalDate from, LocalDate through) {
        owned(account, caller);
        if (page < 0 || page > 100000 || size < 1 || size > 100 || (from != null && through != null && from.isAfter(through))) {
            throw invalid("Check the page, size and date range.");
        }
        if ((from != null && (from.getYear() < 1970 || from.getYear() > 9998))
            || (through != null && (through.getYear() < 1970 || through.getYear() > 9998))) {
            throw invalid("Use a date between the years 1970 and 9998.");
        }
        Instant start = from == null ? Instant.EPOCH : from.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant end = (through == null ? LocalDate.of(9999, 1, 1) : through.plusDays(1))
            .atStartOfDay().toInstant(ZoneOffset.UTC);
        var items = repository.statement(account, start, end, page, size);
        return new Statement(items.subList(0, Math.min(items.size(), size)), page, size, items.size() > size);
    }

    private boolean isOwner(UUID id, UUID caller) {
        return repository.account(id).map(account -> account.owner().equals(caller)).orElse(false);
    }

    private TransferRepository.Account owned(UUID id, UUID caller) {
        return repository.account(id).filter(account -> account.owner().equals(caller))
            .orElseThrow(TransferService::missing);
    }

    private static String fingerprint(String canonical) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("Java does not provide SHA-256", failure);
        }
    }

    static ApiException missing() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "The requested resource was not found.");
    }

    static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", message);
    }
}
