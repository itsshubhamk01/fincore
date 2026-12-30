package com.portfolio.fincore.accounts;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountService {
    private final AccountRepository accounts;

    AccountService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    List<AccountSummary> listOwnedAccounts(UUID ownerId) {
        return accounts.findByOwnerIdOrderById(ownerId).stream().map(Account::summary).toList();
    }
}
