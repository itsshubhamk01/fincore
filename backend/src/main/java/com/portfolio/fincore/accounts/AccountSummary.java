package com.portfolio.fincore.accounts;

import java.util.UUID;

record AccountSummary(UUID id, String maskedNumber, String availableBalance, String currency, String status) {}
