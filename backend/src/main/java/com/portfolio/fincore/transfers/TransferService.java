package com.portfolio.fincore.transfers;

import com.portfolio.fincore.common.ApiException;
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

    TransferService(TransferRepository repository) {
        this.repository = repository;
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
        var previous = repository.reserve(caller, key, hash, transferId);
        if (previous.isPresent()) {
            if (!previous.get().hash().equals(hash)) {
                throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "This key already identifies a different request.");
            }
            return new Creation(withEntries(repository.find(previous.get().transferId()).orElseThrow()), true);
        }
        owned(request.sourceId(), caller);
        var locked = repository.lockAccounts(request.sourceId(), request.destinationId());
        var source = locked.stream().filter(account -> account.id().equals(request.sourceId()) && account.owner().equals(caller))
            .findFirst().orElseThrow(TransferService::missing);
        var destination = locked.stream().filter(account -> account.id().equals(request.destinationId()))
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
        List<TransferView.Entry> entries = rejection == null ? List.of(
            new TransferView.Entry(source.id(), "DEBIT", amount.toPlainString()),
            new TransferView.Entry(destination.id(), "CREDIT", amount.toPlainString())) : List.of();
        var result = new TransferView(transferId, source.id(), destination.id(), amount.toPlainString(),
            request.currency(), rejection == null ? "COMPLETED" : "REJECTED", rejection,
            Instant.now().truncatedTo(ChronoUnit.MICROS), entries);
        repository.save(result, caller, key);
        if (rejection == null) {
            if (!repository.balance(source, newSource) || !repository.balance(destination, newDestination)) {
                throw new ApiException(HttpStatus.CONFLICT, "BALANCE_CHANGED", "An account changed during the transfer.");
            }
            entries.forEach(entry -> repository.append(result.transferId(), entry, result.createdAt()));
        }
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
            transfer.amount(), transfer.currency(), transfer.status(), transfer.rejectionCode(), transfer.createdAt(),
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
