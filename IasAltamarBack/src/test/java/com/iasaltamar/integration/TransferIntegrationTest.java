package com.iasaltamar.integration;

import io.r2dbc.spi.ConnectionFactory;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.r2dbc.connection.init.ResourceDatabasePopulator;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Flux;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class TransferIntegrationTest {

    private static final String TRANSFERS = "/v1/transferencias";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.r2dbc.url", () -> "r2dbc:postgresql://%s:%d/%s".formatted(
                POSTGRES.getHost(), POSTGRES.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT), POSTGRES.getDatabaseName()));
        registry.add("spring.r2dbc.username", POSTGRES::getUsername);
        registry.add("spring.r2dbc.password", POSTGRES::getPassword);
    }

    @TestConfiguration
    static class FixedClock {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-03T15:04:05Z"), ZoneOffset.UTC);
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private WebTestClient client;

    @Autowired
    private DatabaseClient database;

    @Autowired
    private ConnectionFactory connectionFactory;

    @BeforeEach
    void resetData() {
        database.sql("DELETE FROM transfers").then()
                .then(database.sql("DELETE FROM accounts").then())
                .then(new ResourceDatabasePopulator(new ClassPathResource("data.sql")).populate(connectionFactory))
                .block();
    }

    @Nested
    class AppliedTransfers {

        @Test
        void returnsTheReceiptWithTheThirdPartyAccountMasked() {
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 250000))
                    .expectStatus().isCreated()
                    .expectBody().json("""
                            {"id":"T-0007","status":"APLICADA","sourceAccount":"4570018821",
                             "destinationAccount":"XXXXXX3307","amount":250000,"createdAt":"2026-12-03T15:04:05Z"}
                            """, true);

            assertThat(balance("4570018821")).isEqualTo(7_000_000);
            assertThat(balance("4570033307")).isEqualTo(890_000);
        }

        @Test
        void showsTheClientsOwnDestinationInFull() {
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570026134", 100000))
                    .expectStatus().isCreated()
                    .expectBody().jsonPath("$.destinationAccount").isEqualTo("4570026134");
        }
    }

    @Nested
    class Idempotency {

        @Test
        void repeatedRequestReturnsTheOriginalAndAppliesOnce() {
            UUID key = UUID.randomUUID();
            String body = body("4570018821", "4570033307", 250000);

            byte[] original = post("C-1001", key, body).expectStatus().isCreated()
                    .expectBody().returnResult().getResponseBody();
            byte[] repeated = post("C-1001", key, body).expectStatus().isOk()
                    .expectBody().returnResult().getResponseBody();

            assertThat(repeated).isEqualTo(original);
            assertThat(balance("4570018821")).isEqualTo(7_000_000);
        }

        @Test
        void sameKeyWithAnotherBodyIsAConflict() {
            UUID key = UUID.randomUUID();
            post("C-1001", key, body("4570018821", "4570033307", 250000)).expectStatus().isCreated();

            post("C-1001", key, body("4570018821", "4570033307", 260000))
                    .expectStatus().isEqualTo(409)
                    .expectBody().jsonPath("$.code").isEqualTo("IDEMPOTENCIA_CONFLICTO");
        }

        @Test
        void repeatedRejectedRequestGetsTheSameRejection() {
            UUID key = UUID.randomUUID();
            String body = body("4570026134", "4570033307", 2000000);

            post("C-1001", key, body).expectStatus().isEqualTo(422);
            post("C-1001", key, body).expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("SALDO_INSUFICIENTE");
            assertThat(countTransfersWithKey(key)).isEqualTo(1);
        }

        @Test
        void concurrentRetriesApplyTheTransferOnce() {
            UUID key = UUID.randomUUID();

            List<Integer> statuses = sendConcurrently(10, index -> key, index -> body("4570018821", "4570033307", 250000));

            assertThat(statuses).containsOnly(201, 200).containsOnlyOnce(201);
            assertThat(countTransfersWithKey(key)).isEqualTo(1);
            assertThat(balance("4570018821")).isEqualTo(7_000_000);
        }
    }

    @Nested
    class BusinessRules {

        @ParameterizedTest(name = "{3}")
        @CsvSource({
                "4570018821, 4570018821, 1000,    MISMA_CUENTA",
                "4570018821, 4570041952, 1000,    CUENTA_DESTINO_NO_DISPONIBLE",
                "4570018821, 4570099999, 1000,    CUENTA_DESTINO_NO_DISPONIBLE",
                "4570026134, 4570033307, 1180001, SALDO_INSUFICIENTE"
        })
        void rejectedTransferDoesNotChangeBalances(String source, String destination, long amount, String code) {
            long sourceBalance = balance(source);

            post("C-1001", UUID.randomUUID(), body(source, destination, amount))
                    .expectStatus().isEqualTo(422)
                    .expectBody().json("{\"code\":\"%s\",\"fields\":[]}".formatted(code));

            assertThat(balance(source)).isEqualTo(sourceBalance);
        }

        @Test
        void blockedSourceAccountIsUnavailable() {
            post("C-3003", UUID.randomUUID(), body("4570041952", "4570033307", 1000))
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("CUENTA_ORIGEN_NO_DISPONIBLE");
        }

        @Test
        void dailyLimitAddsUpAllTheClientAccounts() {
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 3000000)).expectStatus().isCreated();
            post("C-1001", UUID.randomUUID(), body("4570026134", "4570033307", 1000000)).expectStatus().isCreated();
            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 1000000)).expectStatus().isCreated();

            post("C-1001", UUID.randomUUID(), body("4570018821", "4570033307", 1000))
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.code").isEqualTo("LIMITE_DIARIO_EXCEDIDO");
        }

        @Test
        void concurrentTransfersNeverExceedTheDailyLimit() {
            List<Integer> statuses = sendConcurrently(16, index -> UUID.randomUUID(),
                    index -> body(index % 4 == 0 ? "4570026134" : "4570018821", "4570033307", 1000000));

            assertThat(statuses.stream().filter(status -> status == 201)).hasSize(5);
            assertThat(balance("4570033307")).isEqualTo(640_000 + 5_000_000);
            assertThat(balance("4570018821") + balance("4570026134")).isEqualTo(8_430_000 - 5_000_000);
        }
    }

    @Nested
    class Queries {

        @Test
        void listsNewestFirstWithThirdPartyAccountsMasked() {
            get("C-1001", "sourceAccount=4570018821")
                    .expectStatus().isOk()
                    .expectBody().json("""
                            {"items":[
                              {"id":"T-0004","status":"RECHAZADA","rejectionReason":"CUENTA_DESTINO_NO_DISPONIBLE",
                               "sourceAccount":"4570018821","destinationAccount":"XXXXXX1952","amount":300000,
                               "createdAt":"2026-12-02T02:10:00Z"},
                              {"id":"T-0003","status":"APLICADA","destinationAccount":"4570026134","amount":800000},
                              {"id":"T-0001","status":"APLICADA","destinationAccount":"XXXXXX3307","amount":2500000}
                            ],"nextCursor":null}
                            """);
        }

        @Test
        void ordersByCreationDateAndNotById() {
            database.sql("""
                    INSERT INTO transfers (id, client_id, source_account, destination_account, amount, status, created_at)
                    VALUES (100, 'C-1001', '4570018821', '4570033307', 1000, 'APPLIED', '2026-11-30T12:00:00Z')
                    """).then().block();

            get("C-1001", "sourceAccount=4570018821")
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.items[*].id").isEqualTo(List.of("T-0004", "T-0003", "T-0001", "T-0100"));
        }

        @Test
        void paginatesWithTheCursor() {
            get("C-1001", "sourceAccount=4570018821&limit=2")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.items[*].id").isEqualTo(List.of("T-0004", "T-0003"))
                    .jsonPath("$.nextCursor").isEqualTo("T-0003");

            get("C-1001", "sourceAccount=4570018821&limit=2&cursor=T-0003")
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.items[*].id").isEqualTo(List.of("T-0001"))
                    .jsonPath("$.nextCursor").isEmpty();
        }

        @ParameterizedTest
        @CsvSource({"4570033307", "4570099999"})
        void accountOfAnotherClientIsForbidden(String account) {
            get("C-1001", "sourceAccount=" + account)
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("CUENTA_NO_AUTORIZADA");
        }

        @Test
        void missingAccountIsInvalid() {
            get("C-1001", "limit=5")
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.fields[0].field").isEqualTo("sourceAccount");
        }

        @Test
        void invalidParametersAreListed() {
            get("C-1001", "sourceAccount=123&limit=101")
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("DATOS_INVALIDOS")
                    .jsonPath("$.fields[*].field").value(Matchers.containsInAnyOrder("sourceAccount", "limit"));
        }
    }

    @Nested
    class InvalidRequests {

        @Test
        void missingClientIsUnauthenticated() {
            client.post().uri(TRANSFERS)
                    .header("Idempotency-Key", UUID.randomUUID().toString())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body("4570018821", "4570033307", 1000))
                    .exchange()
                    .expectStatus().isUnauthorized()
                    .expectBody().jsonPath("$.code").isEqualTo("NO_AUTENTICADO");
        }

        @Test
        void sourceAccountOfAnotherClientIsForbidden() {
            post("C-1001", UUID.randomUUID(), body("4570033307", "4570026134", 1000))
                    .expectStatus().isForbidden()
                    .expectBody().jsonPath("$.code").isEqualTo("CUENTA_NO_AUTORIZADA");
        }

        @Test
        void listsEveryInvalidField() {
            post("C-1001", UUID.randomUUID(), """
                    {"sourceAccount":"4570018821","destinationAccount":"123","amount":500,"description":"%s"}
                    """.formatted("x".repeat(61)))
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.code").isEqualTo("DATOS_INVALIDOS")
                    .jsonPath("$.fields.length()").isEqualTo(3);
        }

        @Test
        void amountMustBeAnInteger() {
            post("C-1001", UUID.randomUUID(), """
                    {"sourceAccount":"4570018821","destinationAccount":"4570033307","amount":250000.5}
                    """)
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.fields[0].field").isEqualTo("amount");
        }

        @Test
        void idempotencyKeyMustBeAUuid() {
            client.post().uri(TRANSFERS)
                    .header("X-Cliente-Id", "C-1001")
                    .header("Idempotency-Key", "abc")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body("4570018821", "4570033307", 1000))
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.fields[0].field").isEqualTo("Idempotency-Key");
        }
    }

    private WebTestClient.ResponseSpec post(String clientId, UUID key, String body) {
        return client.post().uri(TRANSFERS)
                .header("X-Cliente-Id", clientId)
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .exchange();
    }

    private WebTestClient.ResponseSpec get(String clientId, String query) {
        return client.get().uri(TRANSFERS + "?" + query)
                .header("X-Cliente-Id", clientId)
                .exchange();
    }

    private List<Integer> sendConcurrently(int requests, java.util.function.IntFunction<UUID> key,
                                           java.util.function.IntFunction<String> body) {
        WebClient webClient = WebClient.create("http://localhost:" + port);
        return Flux.range(0, requests)
                .flatMap(index -> webClient.post().uri(TRANSFERS)
                        .header("X-Cliente-Id", "C-1001")
                        .header("Idempotency-Key", key.apply(index).toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(body.apply(index))
                        .exchangeToMono(response -> response.releaseBody().thenReturn(response.statusCode().value())),
                        requests)
                .collectList()
                .block();
    }

    private long balance(String accountNumber) {
        return database.sql("SELECT balance FROM accounts WHERE number = :number")
                .bind("number", accountNumber)
                .map(row -> row.get("balance", Long.class))
                .one()
                .block();
    }

    private long countTransfersWithKey(UUID key) {
        return database.sql("SELECT COUNT(*) FROM transfers WHERE idempotency_key = :key")
                .bind("key", key)
                .map(row -> row.get(0, Long.class))
                .one()
                .block();
    }

    private static String body(String source, String destination, long amount) {
        return "{\"sourceAccount\":\"%s\",\"destinationAccount\":\"%s\",\"amount\":%d}".formatted(source, destination, amount);
    }
}
