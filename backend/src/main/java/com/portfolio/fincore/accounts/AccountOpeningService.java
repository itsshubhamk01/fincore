package com.portfolio.fincore.accounts;

import java.util.Locale;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AccountOpeningService {
    private final JdbcTemplate jdbc;

    AccountOpeningService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    AccountSummary open(UUID user) {
        UUID id = UUID.randomUUID();
        String number = String.format(Locale.ROOT, "74%014d",
            jdbc.queryForObject("SELECT nextval('demo_account_number')", Long.class));
        jdbc.update("""
            INSERT INTO accounts (id,owner_id,account_number,currency,available_balance,status)
            VALUES (?,?,?,'INR',0,'ACTIVE')
            """, id, user, number);
        return new AccountSummary(id, "•••• " + number.substring(number.length() - 4), "0.00", "INR", "ACTIVE");
    }
}
