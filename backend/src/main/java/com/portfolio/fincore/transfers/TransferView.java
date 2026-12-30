package com.portfolio.fincore.transfers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

record TransferView(UUID transferId, UUID sourceId, UUID destinationId, String amount, String currency,
                    String status, String rejectionCode, Instant createdAt, UUID reversalOf, List<Entry> entries) {
    record Entry(UUID accountId, String side, String amount) {}
}
