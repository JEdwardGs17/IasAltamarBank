package com.iasaltamar.core.usecase.transfer;

import com.iasaltamar.core.domain.errors.IdempotencyConflictException;
import com.iasaltamar.core.domain.errors.UnauthorizedAccountException;
import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.AccountStatus;
import com.iasaltamar.core.domain.model.AccountType;
import com.iasaltamar.core.domain.model.RejectionReason;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferStatus;
import com.iasaltamar.core.ports.output.AccountGateway;
import com.iasaltamar.core.ports.output.TransactionGateway;
import com.iasaltamar.core.ports.output.TransferGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferUseCaseImplTest {

    private static final Instant NOW = Instant.parse("2026-12-03T15:04:05Z");

    @Mock
    private AccountGateway accountGateway;

    @Mock
    private TransferGateway transferGateway;

    @Mock
    private TransactionGateway transactionGateway;

    private TransferUseCaseImpl transferUseCase;

    private Account source;
    private Account destination;
    private Transfer request;

    @BeforeEach
    void setUp() {
        transferUseCase = new TransferUseCaseImpl(accountGateway, transferGateway, transactionGateway,
                Clock.fixed(NOW, ZoneOffset.UTC));
        source = new Account("4570018821", "C-1001", AccountType.SAVINGS, "Nómina", AccountStatus.ACTIVE, 7_250_000);
        destination = new Account("4570033307", "C-2002", AccountType.SAVINGS, "Principal", AccountStatus.ACTIVE, 640_000);
        request = Transfer.builder()
                .clientId("C-1001")
                .idempotencyKey(UUID.randomUUID())
                .sourceAccount("4570018821")
                .destinationAccount("4570033307")
                .amount(250_000)
                .build();

        lenient().when(transactionGateway.inTransaction(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(accountGateway.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        lenient().when(transferGateway.save(any()))
                .thenAnswer(invocation -> Mono.just(((Transfer) invocation.getArgument(0)).toBuilder().id(7L).build()));
        lenient().when(transferGateway.findByIdempotencyKey(any(), any())).thenReturn(Mono.empty());
        lenient().when(transferGateway.sumAppliedAmount(any(), any(), any())).thenReturn(Mono.just(0L));
    }

    private void lockedAccounts(Account... accounts) {
        when(accountGateway.lockForTransfer("C-1001", "4570033307")).thenReturn(Flux.just(accounts));
    }

    @Test
    void appliesTheTransferAndMasksAThirdPartyDestination() {
        lockedAccounts(source, destination);

        StepVerifier.create(transferUseCase.processTransfer(request))
                .assertNext(result -> {
                    assertThat(result.replayed()).isFalse();
                    assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.APPLIED);
                    assertThat(result.transfer().getDestinationAccount()).isEqualTo("XXXXXX3307");
                    assertThat(result.transfer().getCreatedAt()).isEqualTo(NOW);
                })
                .verifyComplete();

        assertThat(source.getBalance()).isEqualTo(7_000_000);
        assertThat(destination.getBalance()).isEqualTo(890_000);
    }

    @Test
    void sumsTheDailyLimitOverTheColombianDay() {
        lockedAccounts(source, destination);

        transferUseCase.processTransfer(request).block();

        verify(transferGateway).sumAppliedAmount("C-1001",
                Instant.parse("2026-12-03T05:00:00Z"), Instant.parse("2026-12-04T05:00:00Z"));
    }

    @Test
    void savesTheRejectionWithoutMovingMoney() {
        lockedAccounts(source, destination);
        when(transferGateway.sumAppliedAmount(eq("C-1001"), any(), any())).thenReturn(Mono.just(4_900_000L));

        StepVerifier.create(transferUseCase.processTransfer(request))
                .assertNext(result -> {
                    assertThat(result.transfer().getStatus()).isEqualTo(TransferStatus.REJECTED);
                    assertThat(result.transfer().getRejectionReason()).isEqualTo(RejectionReason.DAILY_LIMIT_EXCEEDED);
                })
                .verifyComplete();

        verify(accountGateway, never()).save(any());
    }

    @Test
    void rejectsADestinationThatDoesNotExist() {
        lockedAccounts(source);

        StepVerifier.create(transferUseCase.processTransfer(request))
                .assertNext(result -> assertThat(result.transfer().getRejectionReason())
                        .isEqualTo(RejectionReason.DESTINATION_ACCOUNT_UNAVAILABLE))
                .verifyComplete();
    }

    @Test
    void sourceAccountOfAnotherClientIsUnauthorized() {
        source.setClientId("C-2002");
        lockedAccounts(source, destination);

        StepVerifier.create(transferUseCase.processTransfer(request))
                .verifyError(UnauthorizedAccountException.class);

        verify(transferGateway, never()).save(any());
    }

    @Test
    void repeatedRequestReturnsTheOriginalTransfer() {
        lockedAccounts(source, destination);
        Transfer original = request.toBuilder().id(7L).build().apply(NOW.minusSeconds(60));
        when(transferGateway.findByIdempotencyKey("C-1001", request.getIdempotencyKey())).thenReturn(Mono.just(original));

        StepVerifier.create(transferUseCase.processTransfer(request))
                .assertNext(result -> {
                    assertThat(result.replayed()).isTrue();
                    assertThat(result.transfer().getId()).isEqualTo(7L);
                    assertThat(result.transfer().getCreatedAt()).isEqualTo(original.getCreatedAt());
                })
                .verifyComplete();

        verify(transferGateway, never()).save(any());
    }

    @Test
    void getTransfersMasksOnlyThirdPartyDestinations() {
        Account expenses = new Account("4570026134", "C-1001", AccountType.CHECKING, "Gastos", AccountStatus.ACTIVE, 0);
        when(accountGateway.findByClientId("C-1001")).thenReturn(Flux.just(source, expenses));
        Transfer toOwnAccount = request.toBuilder().id(3L).destinationAccount("4570026134").build();
        Transfer toThirdParty = request.toBuilder().id(1L).build();
        when(transferGateway.findBySourceAccount("4570018821", null, 21)).thenReturn(Flux.just(toOwnAccount, toThirdParty));

        StepVerifier.create(transferUseCase.getTransfers("C-1001", "4570018821", null, 20))
                .assertNext(page -> {
                    assertThat(page.items()).extracting(Transfer::getDestinationAccount)
                            .containsExactly("4570026134", "XXXXXX3307");
                    assertThat(page.nextCursor()).isNull();
                })
                .verifyComplete();
    }

    @Test
    void getTransfersReturnsTheCursorWhenThereAreMorePages() {
        when(accountGateway.findByClientId("C-1001")).thenReturn(Flux.just(source));
        when(transferGateway.findBySourceAccount("4570018821", null, 2)).thenReturn(Flux.just(
                request.toBuilder().id(4L).build(), request.toBuilder().id(3L).build()));

        StepVerifier.create(transferUseCase.getTransfers("C-1001", "4570018821", null, 1))
                .assertNext(page -> {
                    assertThat(page.items()).hasSize(1);
                    assertThat(page.nextCursor()).isEqualTo(4L);
                })
                .verifyComplete();
    }

    @Test
    void getTransfersOfAnotherClientAccountIsUnauthorized() {
        when(accountGateway.findByClientId("C-1001")).thenReturn(Flux.just(source));

        StepVerifier.create(transferUseCase.getTransfers("C-1001", "4570033307", null, 20))
                .verifyError(UnauthorizedAccountException.class);
    }

    @Test
    void sameKeyWithDifferentDataIsAConflict() {
        lockedAccounts(source, destination);
        Transfer original = request.toBuilder().amount(999_000).build().apply(NOW);
        when(transferGateway.findByIdempotencyKey("C-1001", request.getIdempotencyKey())).thenReturn(Mono.just(original));

        StepVerifier.create(transferUseCase.processTransfer(request))
                .verifyError(IdempotencyConflictException.class);
    }
}
