package com.portfolio.fincore;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@org.testcontainers.junit.jupiter.Testcontainers
@org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability
@org.springframework.test.annotation.DirtiesContext(classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles({"demo", "kafka", "metrics"})
class IronApiTest {
    @org.testcontainers.junit.jupiter.Container
    static final org.testcontainers.containers.PostgreSQLContainer<?> DATABASE =
        new org.testcontainers.containers.PostgreSQLContainer<>("postgres:17.10-alpine");
    @org.testcontainers.junit.jupiter.Container
    static final org.testcontainers.kafka.KafkaContainer BROKER =
        new org.testcontainers.kafka.KafkaContainer("apache/kafka:4.0.1");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtEncoder encoder;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired com.portfolio.fincore.operations.TransferEvents events;

    @DynamicPropertySource
    static void signingKey(DynamicPropertyRegistry properties) {
        properties.add("spring.kafka.bootstrap-servers", BROKER::getBootstrapServers);
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
        properties.add("FINCORE_WEB_ORIGIN", () -> "https://itsshubhamk01.github.io");
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        properties.add("fincore.jwt.key", () -> Base64.getEncoder().encodeToString(key));
        properties.add("fincore.jwt.issuer", () -> "fincore-iron-test");
    }

    @Test
    void hostedFrontendCorsOnlyAllowsConfiguredOrigin() throws Exception {
        String origin = "https://itsshubhamk01.github.io";
        for (String path : java.util.List.of("/api/transfers", "/actuator/health")) {
            var method = path.startsWith("/api/") ? "POST" : "GET";
            var preflight = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options(path)
                .header("Origin", origin).header("Access-Control-Request-Method", method)
                .header("Access-Control-Request-Headers", "authorization,idempotency-key");
            mvc.perform(preflight).andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", origin));
        }
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/transfers")
                .header("Origin", "https://unrelated.example").header("Access-Control-Request-Method", "POST"))
            .andExpect(status().isForbidden());
    }

    @Test
    void healthAndOpenApiAreAvailable() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['/api/accounts/me']").exists())
            .andExpect(jsonPath("$.paths['/api/auth/login']").exists());
    }

    @Test
    void seededCustomersCanReadOnlyTheirOwnAccount() throws Exception {
        assertSingleAccount("alice@demo.example", "•••• 0001", "1000.00");
        assertSingleAccount("bob@demo.example", "•••• 0002", "250.00");
    }

    @Test
    void protectedEndpointRequiresTokenAndCorrelatesError() throws Exception {
        var response = mvc.perform(get("/api/accounts/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(header().exists("X-Request-Id"))
            .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
            .andReturn().getResponse();
        org.assertj.core.api.Assertions.assertThat(json.readTree(response.getContentAsString()).get("requestId").asText())
            .isEqualTo(response.getHeader("X-Request-Id"));
    }

    @Test
    void rejectsExpiredTokensAndWrongIssuer() throws Exception {
        Instant now = Instant.now();
        for (String token : java.util.List.of(
            token("fincore-iron-test", now.minusSeconds(120)),
            token("different-issuer", now.plusSeconds(300))
        )) {
            mvc.perform(get("/api/accounts/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        }
    }

    @Test
    void rejectsWrongCredentialsAndMalformedLogin() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"alice@demo.example","password":"incorrect"}
                    """))
            .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"not-an-email","password":""}
                    """))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void bronzeTransferStatementsValidationAndOwnership() throws Exception {
        String alice = bearer("alice@demo.example");
        String bob = bearer("bob@demo.example");
        String source = "20000000-0000-4000-8000-000000000001";
        String destination = "20000000-0000-4000-8000-000000000002";
        String body = """
            {"sourceId":"%s","destinationId":"%s","amount":"100.00","currency":"INR"}
            """.formatted(source, destination);
        mvc.perform(post("/api/transfers").header(HttpHeaders.AUTHORIZATION, alice)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        mvc.perform(post("/api/transfers").header(HttpHeaders.AUTHORIZATION, bob)
                .header("Idempotency-Key", "bronze-denied").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isNotFound());
        var transfer = mvc.perform(post("/api/transfers").header(HttpHeaders.AUTHORIZATION, alice)
                .header("Idempotency-Key", "bronze-transfer").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.entries.length()").value(2)).andReturn().getResponse();
        String id = json.readTree(transfer.getContentAsByteArray()).get("transferId").asText();
        mvc.perform(get("/api/transfers/{id}", id).header(HttpHeaders.AUTHORIZATION, bob))
            .andExpect(status().isOk()).andExpect(jsonPath("$.entries[0].side").value("DEBIT"))
            .andExpect(jsonPath("$.entries[1].side").value("CREDIT"));
        mvc.perform(get("/api/accounts/{id}/transactions", source).header(HttpHeaders.AUTHORIZATION, alice)
                .param("size", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].transferId").value(id));
        mvc.perform(get("/api/accounts/{id}/transactions", source).header(HttpHeaders.AUTHORIZATION, bob))
            .andExpect(status().isNotFound());
        mvc.perform(get("/api/accounts/me").header(HttpHeaders.AUTHORIZATION, alice))
            .andExpect(jsonPath("$[0].availableBalance").value("900.00"));
        mvc.perform(get("/api/accounts/me").header(HttpHeaders.AUTHORIZATION, bob))
            .andExpect(jsonPath("$[0].availableBalance").value("350.00"));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void bronzeRegistersAndOpensAnAccount() throws Exception {
        String email = "bronze-new@demo.example";
        String credentials = json.writeValueAsString(java.util.Map.of("email", email, "password", "DemoBank!2026"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(credentials))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("CUSTOMER"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(credentials))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_IN_USE"));
        String auth = bearer(email);
        mvc.perform(post("/api/accounts").header(HttpHeaders.AUTHORIZATION, auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"currency\":\"INR\"}"))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.availableBalance").value("0.00"));
        mvc.perform(get("/api/accounts/me").header(HttpHeaders.AUTHORIZATION, auth))
            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void silverSerializesCompetingDebitsAndReplaysCanonicalRequest() throws Exception {
        String owner = fixtureOwner();
        String alice = "Bearer " + token("fincore-iron-test", Instant.now().plusSeconds(300), owner);
        String source = fixtureAccount(owner, "150.00");
        String target = fixtureAccount(fixtureOwner(), "0.00");
        String keyA = java.util.UUID.randomUUID().toString();
        String keyB = java.util.UUID.randomUUID().toString();
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(() -> { start.await(); return submit(alice, keyA, source, target, "100", 201); });
            var second = pool.submit(() -> { start.await(); return submit(alice, keyB, source, target, "100", 201); });
            start.countDown();
            var a = first.get(15, java.util.concurrent.TimeUnit.SECONDS);
            var b = second.get(15, java.util.concurrent.TimeUnit.SECONDS);
            org.assertj.core.api.Assertions.assertThat(java.util.List.of(a.get("status").asText(), b.get("status").asText()))
                .containsExactlyInAnyOrder("COMPLETED", "REJECTED");
            var replay = submit(alice, keyA, source, target, "100.00", 200);
            org.assertj.core.api.Assertions.assertThat(replay.get("transferId")).isEqualTo(a.get("transferId"));
            org.assertj.core.api.Assertions.assertThat(submit(alice, keyA, source, target, "99", 409).get("code").asText())
                .isEqualTo("IDEMPOTENCY_CONFLICT");
            org.assertj.core.api.Assertions.assertThat(balance(source)).isEqualByComparingTo("50.00");
            org.assertj.core.api.Assertions.assertThat(balance(target)).isEqualByComparingTo("100.00");
            String completed = a.get("status").asText().equals("COMPLETED") ? a.get("transferId").asText() : b.get("transferId").asText();
            Integer entryCount = jdbc.queryForObject("SELECT count(*) FROM ledger_entries WHERE transfer_id = ?::uuid", Integer.class, completed);
            org.assertj.core.api.Assertions.assertThat(entryCount).isEqualTo(2);
        }
    }

    @Test
    void silverRollsBackDebitAfterLedgerWriteFailure() throws Exception {
        String owner = fixtureOwner();
        String alice = "Bearer " + token("fincore-iron-test", Instant.now().plusSeconds(300), owner);
        String source = fixtureAccount(owner, "150.00");
        String target = fixtureAccount(fixtureOwner(), "0.00");
        String key = java.util.UUID.randomUUID().toString();
        String constraint = "test_" + key.replace("-", "");
        jdbc.execute("ALTER TABLE ledger_entries ADD CONSTRAINT " + constraint +
            " CHECK (account_id <> '" + target + "'::uuid) NOT VALID");
        try {
            org.assertj.core.api.Assertions.assertThat(submit(alice, key, source, target, "100", 500).get("code").asText())
                .isEqualTo("STORAGE_ERROR");
            org.assertj.core.api.Assertions.assertThat(balance(source)).isEqualByComparingTo("150.00");
            org.assertj.core.api.Assertions.assertThat(balance(target)).isEqualByComparingTo("0.00");
            Integer count = jdbc.queryForObject("SELECT count(*) FROM transfer_requests WHERE idempotency_key = ?", Integer.class, key);
            org.assertj.core.api.Assertions.assertThat(count).isZero();
        } finally {
            jdbc.execute("ALTER TABLE ledger_entries DROP CONSTRAINT " + constraint);
        }
        submit(alice, key, source, target, "100", 201);
        org.assertj.core.api.Assertions.assertThat(balance(source)).isEqualByComparingTo("50.00");
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void goldDeduplicatesEventsAndReversesWithReviewerOnly() throws Exception {
        String alice = bearer("alice@demo.example");
        String reviewer = bearer("reviewer@demo.example");
        String source = "20000000-0000-4000-8000-000000000001";
        String target = "20000000-0000-4000-8000-000000000002";
        String id = submit(alice, "gold-original", source, target, "100", 201).get("transferId").asText();
        String payload = jdbc.queryForObject("SELECT payload::text FROM outbox_events WHERE aggregate_id = ?::uuid",
            String.class, id);
        events.consume(payload);
        events.consume(payload);
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
            "SELECT count(*) FROM risk_flags WHERE transfer_id = ?::uuid", Integer.class, id)).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("""
            SELECT count(*) FROM audit_events WHERE object_id = ?::uuid AND action = 'TRANSFER_EVENT_CONSUMED'
            """, Integer.class, id)).isEqualTo(1);
        mvc.perform(get("/api/admin/risk-flags").header(HttpHeaders.AUTHORIZATION, alice)).andExpect(status().isForbidden());
        var reverse = "/api/admin/transfers/" + id + "/reverse";
        String reason = json.writeValueAsString(java.util.Map.of("reason", "Verify compensating entries"));
        mvc.perform(post(reverse).header(HttpHeaders.AUTHORIZATION, alice).header("Idempotency-Key", "gold-reversal")
                .contentType(MediaType.APPLICATION_JSON).content(reason)).andExpect(status().isForbidden());
        var response = mvc.perform(post(reverse).header(HttpHeaders.AUTHORIZATION, reviewer).header("Idempotency-Key", "gold-reversal")
                .contentType(MediaType.APPLICATION_JSON).content(reason)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.reversalOf").value(id)).andExpect(jsonPath("$.entries.length()").value(2))
            .andReturn().getResponse();
        String reversal = json.readTree(response.getContentAsByteArray()).get("transferId").asText();
        mvc.perform(post(reverse).header(HttpHeaders.AUTHORIZATION, reviewer).header("Idempotency-Key", "gold-reversal")
                .contentType(MediaType.APPLICATION_JSON).content(reason)).andExpect(status().isOk())
            .andExpect(jsonPath("$.transferId").value(reversal));
        mvc.perform(get("/api/transfers/{id}", id).header(HttpHeaders.AUTHORIZATION, alice))
            .andExpect(jsonPath("$.status").value("COMPLETED")).andExpect(jsonPath("$.entries.length()").value(2));
        org.assertj.core.api.Assertions.assertThat(balance(source)).isEqualByComparingTo("1000.00");
        org.assertj.core.api.Assertions.assertThat(balance(target)).isEqualByComparingTo("250.00");
        mvc.perform(get("/api/admin/audit-events").param("objectId", id).header(HttpHeaders.AUTHORIZATION, reviewer))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(3));
    }

    @Test
    void platinumPublishesAcrossKafkaAndExposesMetrics() throws Exception {
        String owner = fixtureOwner();
        String authorization = "Bearer " + token("fincore-iron-test", Instant.now().plusSeconds(300), owner);
        String source = fixtureAccount(owner, "100.00");
        String destination = fixtureAccount(fixtureOwner(), "0.00");
        String id = submit(authorization, java.util.UUID.randomUUID().toString(), source, destination, "100", 201)
            .get("transferId").asText();
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(30)).until(() ->
            jdbc.queryForObject("""
                SELECT count(*) FROM outbox_events o JOIN consumed_events c ON o.id = c.id
                WHERE o.aggregate_id = ?::uuid AND o.published_at IS NOT NULL
                """, Integer.class, id) == 1);
        mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk())
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                .string(org.hamcrest.Matchers.containsString("fincore_reconciliation_breaches 0.0")));
    }

    private java.math.BigDecimal balance(String account) {
        return jdbc.queryForObject("SELECT available_balance FROM accounts WHERE id = ?::uuid", java.math.BigDecimal.class, account);
    }

    private String fixtureOwner() {
        String id = java.util.UUID.randomUUID().toString();
        jdbc.update("INSERT INTO users (id, email, password_hash, role) VALUES (?::uuid, ?, ?, 'CUSTOMER')",
            id, "test-" + id + "@demo.example", "{disabled}");
        return id;
    }

    private String fixtureAccount(String owner, String amount) {
        String id = java.util.UUID.randomUUID().toString();
        jdbc.update("""
            INSERT INTO accounts (id, owner_id, account_number, currency, available_balance, opening_balance, status)
            VALUES (?::uuid, ?::uuid, '79' || lpad(nextval('demo_account_number')::text, 14, '0'), 'INR', ?::numeric, ?::numeric, 'ACTIVE')
            """, id, owner, amount, amount);
        return id;
    }

    private com.fasterxml.jackson.databind.JsonNode submit(String auth, String key, String source,
        String destination, String amount, int expectedStatus) throws Exception {
        String payload = json.writeValueAsString(java.util.Map.of(
            "sourceId", source, "destinationId", destination, "amount", amount, "currency", "INR"));
        var response = mvc.perform(post("/api/transfers").header(HttpHeaders.AUTHORIZATION, auth)
                .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(payload))
            .andExpect(status().is(expectedStatus)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    private String bearer(String email) throws Exception {
        var response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("email", email, "password", "DemoBank!2026"))))
            .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + json.readTree(response.getContentAsByteArray()).get("accessToken").asText();
    }

    private void assertSingleAccount(String email, String maskedNumber, String balance) throws Exception {
        var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(java.util.Map.of("email", email, "password", "DemoBank!2026"))))
            .andExpect(status().isOk())
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(jsonPath("$.role").value("CUSTOMER"))
            .andReturn().getResponse();
        String token = json.readTree(login.getContentAsString()).get("accessToken").asText();
        mvc.perform(get("/api/accounts/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].maskedNumber").value(maskedNumber))
            .andExpect(jsonPath("$[0].availableBalance").value(balance))
            .andExpect(jsonPath("$[0].accountNumber").doesNotExist());
    }

    private String token(String issuer, Instant expiresAt) {
        return token(issuer, expiresAt, "10000000-0000-4000-8000-000000000001");
    }

    private String token(String issuer, Instant expiresAt, String subject) {
        var claims = JwtClaimsSet.builder().issuer(issuer)
            .subject(subject).claim("roles", java.util.List.of("CUSTOMER"))
            .expiresAt(expiresAt).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();
    }
}
