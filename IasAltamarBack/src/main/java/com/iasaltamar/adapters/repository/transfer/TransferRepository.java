package com.iasaltamar.adapters.repository.transfer;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

public interface TransferRepository extends ReactiveCrudRepository<TransferEntity, Long> {

    Mono<TransferEntity> findByClientIdAndIdempotencyKey(String clientId, UUID idempotencyKey);

    @Query("""
            SELECT CAST(COALESCE(SUM(amount), 0) AS BIGINT)
            FROM transfers
            WHERE client_id = :clientId
              AND status = 'APPLIED'
              AND created_at >= :from
              AND created_at < :to
            """)
    Mono<Long> sumAppliedAmount(String clientId, Instant from, Instant to);
}
