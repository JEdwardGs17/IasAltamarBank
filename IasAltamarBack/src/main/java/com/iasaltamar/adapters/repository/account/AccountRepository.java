package com.iasaltamar.adapters.repository.account;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

public interface AccountRepository extends ReactiveCrudRepository<AccountEntity, String> {

    // Locks in account number order so concurrent transfers between the same accounts never deadlock.
    @Query("""
            SELECT number, client_id, type, alias, status, balance
            FROM accounts
            WHERE client_id = :clientId OR number = :destinationAccount
            ORDER BY number
            FOR UPDATE
            """)
    Flux<AccountEntity> lockForTransfer(String clientId, String destinationAccount);

    Flux<AccountEntity> findByClientId(String clientId);
}
