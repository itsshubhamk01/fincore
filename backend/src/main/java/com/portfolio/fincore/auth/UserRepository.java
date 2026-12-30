package com.portfolio.fincore.auth;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface UserRepository extends JpaRepository<BankUser, UUID> {
    Optional<BankUser> findByEmail(String email);
}
