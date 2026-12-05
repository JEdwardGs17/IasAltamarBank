package com.iasaltamar.adapters.repository.transfer;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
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

    @Query("""
            SELECT id, client_id, source_account, destination_account, amount, description,
                   status, rejection_reason, created_at, idempotency_key
            FROM transfers
            WHERE source_account = :sourceAccount
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<TransferEntity> findFirstPage(String sourceAccount, int limit);

    @Query("""
            SELECT id, client_id, source_account, destination_account, amount, description,
                   status, rejection_reason, created_at, idempotency_key
            FROM transfers
            WHERE source_account = :sourceAccount
              AND (created_at, id) < (SELECT created_at, id FROM transfers WHERE id = :cursor)
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<TransferEntity> findPageAfter(String sourceAccount, Long cursor, int limit);
}
