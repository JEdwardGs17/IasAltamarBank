package com.iasaltamar.core.usecase.transfer;

import com.iasaltamar.core.domain.constants.TransferConstants;
import com.iasaltamar.core.domain.dto.TransferPage;
import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.errors.BusinessRuleException;
import com.iasaltamar.core.domain.errors.IdempotencyConflictException;
import com.iasaltamar.core.domain.errors.UnauthorizedAccountException;
import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.RejectionReason;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.ports.input.TransferUseCase;
import com.iasaltamar.core.ports.output.AccountGateway;
import com.iasaltamar.core.ports.output.TransactionGateway;
import com.iasaltamar.core.ports.output.TransferGateway;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor
public class TransferUseCaseImpl implements TransferUseCase {

    private final AccountGateway accountGateway;
    private final TransferGateway transferGateway;
    private final TransactionGateway transactionGateway;
    private final Clock clock;

    @Override
    public Mono<TransferResult> processTransfer(Transfer request) {
        Mono<TransferResult> result = accountGateway
                .lockForTransfer(request.getClientId(), request.getDestinationAccount())
                .collectMap(Account::getNumber)
                .flatMap(accounts -> {
                    Account source = findAuthorizedSource(request, accounts);
                    Account destination = accounts.get(request.getDestinationAccount());
                    boolean ownDestination = destination != null && destination.belongsTo(request.getClientId());

                    return findOriginal(request)
                            .switchIfEmpty(Mono.defer(() -> process(request, source, destination)))
                            .map(outcome -> ownDestination ? outcome : outcome.withMaskedDestination());
                });

        return transactionGateway.inTransaction(result);
    }

    @Override
    public Mono<TransferPage> getTransfers(String clientId, String sourceAccount, Long cursor, int limit) {
        return accountGateway.findByClientId(clientId)
                .map(Account::getNumber)
                .collect(Collectors.toSet())
                .flatMap(ownAccounts -> {
                    if (!ownAccounts.contains(sourceAccount)) {
                        return Mono.error(new UnauthorizedAccountException());
                    }
                    return transferGateway.findBySourceAccount(sourceAccount, cursor, limit + 1)
                            .map(transfer -> visibleTo(ownAccounts, transfer))
                            .collectList()
                            .map(transfers -> TransferPage.of(transfers, limit));
                });
    }

    private static Transfer visibleTo(Set<String> ownAccounts, Transfer transfer) {
        return ownAccounts.contains(transfer.getDestinationAccount()) ? transfer : transfer.maskDestination();
    }

    private Account findAuthorizedSource(Transfer request, Map<String, Account> accounts) {
        Account source = accounts.get(request.getSourceAccount());
        if (source == null || !source.belongsTo(request.getClientId())) {
            throw new UnauthorizedAccountException();
        }
        return source;
    }

    private Mono<TransferResult> findOriginal(Transfer request) {
        return transferGateway.findByIdempotencyKey(request.getClientId(), request.getIdempotencyKey())
                .map(original -> {
                    if (!original.isSameRequestAs(request)) {
                        throw new IdempotencyConflictException();
                    }
                    return TransferResult.replayed(original);
                });
    }

    private Mono<TransferResult> process(Transfer request, Account source, Account destination) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant startOfDay = startOfColombianDay(now);

        return transferGateway.sumAppliedAmount(request.getClientId(), startOfDay, startOfDay.plus(1, ChronoUnit.DAYS))
                .flatMap(appliedToday -> apply(request, source, destination, appliedToday, now))
                .onErrorResume(BusinessRuleException.class,
                        rejection -> transferGateway.save(request.reject(rejection.getReason(), now)))
                .map(TransferResult::processed);
    }

    private Mono<Transfer> apply(Transfer request, Account source, Account destination, long appliedToday, Instant now) {
        request.validateDifferentAccounts();
        validateActive(source, RejectionReason.SOURCE_ACCOUNT_UNAVAILABLE);
        validateActive(destination, RejectionReason.DESTINATION_ACCOUNT_UNAVAILABLE);
        request.validateDailyLimit(appliedToday);

        source.withdraw(request.getAmount());
        destination.deposit(request.getAmount());

        return accountGateway.save(source)
                .then(accountGateway.save(destination))
                .then(transferGateway.save(request.apply(now)));
    }

    private static void validateActive(Account account, RejectionReason reason) {
        if (account == null || !account.isActive()) {
            throw new BusinessRuleException(reason);
        }
    }

    private static Instant startOfColombianDay(Instant instant) {
        return instant.atOffset(TransferConstants.COLOMBIA_OFFSET)
                .toLocalDate()
                .atStartOfDay()
                .toInstant(TransferConstants.COLOMBIA_OFFSET);
    }
}
