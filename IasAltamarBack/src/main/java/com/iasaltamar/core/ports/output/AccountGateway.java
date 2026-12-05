package com.iasaltamar.core.ports.output;

import com.iasaltamar.core.domain.model.Account;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface AccountGateway {

    Flux<Account> lockForTransfer(String clientId, String destinationAccount);

    Flux<Account> findByClientId(String clientId);

    Mono<Account> save(Account account);
}
