package com.iasaltamar.core.domain.model;

import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.UUID;

@Value
@Builder(toBuilder = true)
public class Transfer {

    Long id;
    String clientId;
    String sourceAccount;
    String destinationAccount;
    long amount;
    String description;
    TransferStatus status;
    RejectionReason rejectionReason;
    Instant createdAt;
    UUID idempotencyKey;
}
