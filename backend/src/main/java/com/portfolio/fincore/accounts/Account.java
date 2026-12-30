package com.portfolio.fincore.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "accounts")
class Account {
    @Id
    private UUID id;
    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;
    @Column(name = "account_number", nullable = false)
    private String accountNumber;
    @Column(nullable = false)
    private String currency;
    @Column(name = "available_balance", nullable = false, precision = 19, scale = 2)
    private BigDecimal availableBalance;
    @Version
    private long version;
    @Column(nullable = false)
    private String status;

    protected Account() {}

    AccountSummary summary() {
        return new AccountSummary(id, "•••• " + accountNumber.substring(accountNumber.length() - 4),
            availableBalance.toPlainString(), currency, status);
    }
}
