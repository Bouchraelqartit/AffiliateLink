package com.affiliateLink.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.docker.compose.enabled=false",
        "spring.jpa.show-sql=false",
        // Public test fixture: never use this key outside tests.
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(RegistrationIntegrationTest.DatabaseConfiguration.class)
class RegistrationIntegrationTest {

    private static final String PASSWORD = "Demo-password-123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registersAdvertiserAndReturnsNoSecrets() throws Exception {
        String email = "advertiser.integration@example.test";

        register("advertiser", advertiserBody(email, PASSWORD))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountId").isNumber())
                .andExpect(jsonPath("$.profileId").isNumber())
                .andExpect(jsonPath("$.role").value("ADVERTISER"))
                .andExpect(jsonPath("$.profileStatus").value("PENDING"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist());

        assertRows(email, 1);

        String hash = jdbc.queryForObject(
                "SELECT password_hash FROM auth_user_accounts WHERE email = ?",
                String.class,
                email
        );

        assertNotEquals(PASSWORD, hash);
        assertTrue(passwordEncoder.matches(PASSWORD, hash));

        String profileStatus = jdbc.queryForObject(
                "SELECT status FROM profile_profiles WHERE email = ?",
                String.class,
                email
        );

        assertEquals("PENDING", profileStatus);
    }

    @Test
    void registersPublisher() throws Exception {
        String email = "publisher.integration@example.test";

        Map<String, Object> body = Map.of(
                "email", email,
                "password", PASSWORD,
                "firstName", "Demo",
                "lastName", "Publisher",
                "niche", "TECH",
                "bio", "Integration test",
                "country", "MA"
        );

        register("publisher", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountId").isNumber())
                .andExpect(jsonPath("$.profileId").isNumber())
                .andExpect(jsonPath("$.role").value("PUBLISHER"))
                .andExpect(jsonPath("$.profileStatus").value("PENDING"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist());

        assertRows(email, 1);
    }

    @Test
    void rejectsDuplicateEmailWithoutCreatingExtraRows() throws Exception {
        String email = "duplicate.integration@example.test";

        register("advertiser", advertiserBody(email, PASSWORD))
                .andExpect(status().isCreated());

        register("advertiser", advertiserBody(email, PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").isNotEmpty());

        assertRows(email, 1);
    }

    @Test
    void rejectsShortPasswordWithoutWritingToDatabase() throws Exception {
        String email = "invalid.integration@example.test";

        register("advertiser", advertiserBody(email, "court"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.detail").isNotEmpty());

        assertRows(email, 0);
    }

    @Test
    void rollsBackProfileWhenAccountInsertFails() throws Exception {
        String email = "rollback.integration@example.test";

        // Cette contrainte existe uniquement dans la base temporaire du test.
        jdbc.execute("""
                ALTER TABLE auth_user_accounts
                ADD CONSTRAINT test_reject_registration
                CHECK (email <> 'rollback.integration@example.test')
                """);

        try {
            register("advertiser", advertiserBody(email, PASSWORD))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.title").value("Conflict"))
                    .andExpect(jsonPath("$.detail")
                            .value("A database constraint was violated"));

            // Le compte échoue : la création du profil doit être annulée.
            assertRows(email, 0);
        } finally {
            jdbc.execute("""
                    ALTER TABLE auth_user_accounts
                    DROP CONSTRAINT test_reject_registration
                    """);
        }
    }

    @Test
    void concurrentRegistrationsCreateOnlyOneAccount() throws Exception {
        String email = "concurrent.integration@example.test";

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> attempt = () -> {
            ready.countDown();

            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Start signal not received");
            }

            return register("advertiser", advertiserBody(email, PASSWORD))
                    .andReturn()
                    .getResponse()
                    .getStatus();
        };

        try {
            Future<Integer> first = executor.submit(attempt);
            Future<Integer> second = executor.submit(attempt);

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS),
                    "Both registration attempts must be ready"
            );

            start.countDown();

            List<Integer> statuses = List.of(
                            first.get(30, TimeUnit.SECONDS),
                            second.get(30, TimeUnit.SECONDS)
                    )
                    .stream()
                    .sorted()
                    .toList();

            assertEquals(List.of(201, 409), statuses);
            assertRows(email, 1);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "role", "status", "profileStatus", "profileId"
    })
    void clientCannotChoosePrivilegesOrAnotherProfile(
            String field
    ) throws Exception {
        String ownerEmail = "owner-" + field + "@example.test";
        String attackerEmail = "attempt-" + field + "@example.test";

        register("advertiser", advertiserBody(ownerEmail, PASSWORD))
                .andExpect(status().isCreated());

        long ownerProfileId = jdbc.queryForObject(
                "SELECT profile_id FROM auth_user_accounts WHERE email = ?",
                Long.class,
                ownerEmail
        );

        Map<String, Object> body =
                advertiserBody(attackerEmail, PASSWORD);

        Object attemptedValue = switch (field) {
            case "role" -> "ADMIN";
            case "status", "profileStatus" -> "ACTIVE";
            case "profileId" -> ownerProfileId;
            default -> throw new IllegalArgumentException("Unknown field");
        };

        body.put(field, attemptedValue);

        ResultActions result = register("advertiser", body);

        int httpStatus = result.andReturn()
                .getResponse()
                .getStatus();

        assertTrue(
                httpStatus == 201 || httpStatus == 400,
                "Extra fields must be ignored safely or rejected"
        );

        if (httpStatus == 400) {
            result.andExpect(jsonPath("$.title").value("Bad Request"))
                    .andExpect(jsonPath("$.detail").isNotEmpty());

            assertRows(attackerEmail, 0);
        } else {
            result.andExpect(jsonPath("$.role").value("ADVERTISER"))
                    .andExpect(jsonPath("$.profileStatus").value("PENDING"))
                    .andExpect(jsonPath("$.password").doesNotExist())
                    .andExpect(jsonPath("$.passwordHash").doesNotExist())
                    .andExpect(jsonPath("$.accessToken").doesNotExist())
                    .andExpect(jsonPath("$.refreshToken").doesNotExist());

            Map<String, Object> stored = jdbc.queryForMap(
                    """
                    SELECT a.role, a.profile_id, p.status
                    FROM auth_user_accounts a
                    JOIN profile_profiles p ON p.id = a.profile_id
                    WHERE a.email = ?
                    """,
                    attackerEmail
            );

            assertEquals("ADVERTISER", stored.get("role"));
            assertEquals("PENDING", stored.get("status"));

            long actualProfileId =
                    ((Number) stored.get("profile_id")).longValue();

            assertNotEquals(ownerProfileId, actualProfileId);
            assertRows(attackerEmail, 1);
        }

        assertRows(ownerEmail, 1);
    }

    private ResultActions register(
            String type,
            Map<String, Object> body
    ) throws Exception {
        return mockMvc.perform(
                post("/api/auth/register/" + type)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body))
        );
    }

    private Map<String, Object> advertiserBody(
            String email,
            String password
    ) {
        return new HashMap<>(Map.of(
                "email", email,
                "password", password,
                "companyName", "Integration Brand",
                "sector", "TECH",
                "website", "https://example.test"
        ));
    }

    private void assertRows(String email, int expected) {
        int accounts = jdbc.queryForObject(
                "SELECT COUNT(*) FROM auth_user_accounts WHERE email = ?",
                Integer.class,
                email
        );

        int profiles = jdbc.queryForObject(
                "SELECT COUNT(*) FROM profile_profiles WHERE email = ?",
                Integer.class,
                email
        );

        assertEquals(expected, accounts, "Unexpected account count");
        assertEquals(expected, profiles, "Unexpected profile count");
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DatabaseConfiguration {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:16")
                    .withDatabaseName("affiliatelink_test");
        }
    }
}