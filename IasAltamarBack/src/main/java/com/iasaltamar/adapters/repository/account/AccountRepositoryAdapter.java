package com.iasaltamar.adapters.repository.account;

import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.ports.output.AccountGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
@RequiredArgsConstructor
public class AccountRepositoryAdapter implements AccountGateway {

    private final AccountRepository accountRepository;

    @Override
    public Flux<Account> lockForTransfer(String clientId, String destinationAccount) {
        return accountRepository.lockForTransfer(clientId, destinationAccount)
                .map(AccountEntity::toDomain);
    }

    @Override
    public Flux<Account> findByClientId(String clientId) {
        return accountRepository.findByClientId(clientId)
                .map(AccountEntity::toDomain);
    }

    @Override
    public Mono<Account> save(Account account) {
        return accountRepository.save(AccountEntity.fromDomain(account))
                .map(AccountEntity::toDomain);
    }
}
