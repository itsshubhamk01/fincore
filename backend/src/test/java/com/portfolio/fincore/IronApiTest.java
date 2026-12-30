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

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ActiveProfiles("demo")
class IronApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtEncoder encoder;

    @DynamicPropertySource
    static void signingKey(DynamicPropertyRegistry properties) {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        properties.add("fincore.jwt.key", () -> Base64.getEncoder().encodeToString(key));
        properties.add("fincore.jwt.issuer", () -> "fincore-iron-test");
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
        var claims = JwtClaimsSet.builder().issuer(issuer)
            .subject("10000000-0000-4000-8000-000000000001")
            .expiresAt(expiresAt).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
            .getTokenValue();
    }
}
