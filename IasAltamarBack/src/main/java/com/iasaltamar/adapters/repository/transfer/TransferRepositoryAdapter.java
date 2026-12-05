package com.iasaltamar.adapters.repository.transfer;

import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.ports.output.TransferGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class TransferRepositoryAdapter implements TransferGateway {

    private final TransferRepository transferRepository;

    @Override
    public Mono<Transfer> save(Transfer transfer) {
        return transferRepository.save(TransferEntity.fromDomain(transfer))
                .map(TransferEntity::toDomain);
    }

    @Override
    public Mono<Transfer> findByIdempotencyKey(String clientId, UUID idempotencyKey) {
        return transferRepository.findByClientIdAndIdempotencyKey(clientId, idempotencyKey)
                .map(TransferEntity::toDomain);
    }

    @Override
    public Mono<Long> sumAppliedAmount(String clientId, Instant from, Instant to) {
        return transferRepository.sumAppliedAmount(clientId, from, to);
    }

    @Override
    public Flux<Transfer> findBySourceAccount(String sourceAccount, Long cursor, int limit) {
        Flux<TransferEntity> page = cursor == null
                ? transferRepository.findFirstPage(sourceAccount, limit)
                : transferRepository.findPageAfter(sourceAccount, cursor, limit);
        return page.map(TransferEntity::toDomain);
    }
}
