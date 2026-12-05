package com.iasaltamar.core.ports.output;

import com.iasaltamar.core.domain.model.Transfer;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

public interface TransferGateway {

    Mono<Transfer> save(Transfer transfer);

    Mono<Transfer> findByIdempotencyKey(String clientId, UUID idempotencyKey);

    Mono<Long> sumAppliedAmount(String clientId, Instant from, Instant to);
}
