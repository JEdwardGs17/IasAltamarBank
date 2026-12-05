package com.iasaltamar.adapters.repository.transfer;

import com.iasaltamar.core.domain.model.RejectionReason;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("transfers")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransferEntity {

    @Id
    private Long id;

    @Column("client_id")
    private String clientId;

    @Column("source_account")
    private String sourceAccount;

    @Column("destination_account")
    private String destinationAccount;

    private long amount;

    private String description;

    private TransferStatus status;

    @Column("rejection_reason")
    private RejectionReason rejectionReason;

    @Column("created_at")
    private Instant createdAt;

    @Column("idempotency_key")
    private UUID idempotencyKey;

    public static TransferEntity fromDomain(Transfer transfer) {
        return TransferEntity.builder()
                .id(transfer.getId())
                .clientId(transfer.getClientId())
                .sourceAccount(transfer.getSourceAccount())
                .destinationAccount(transfer.getDestinationAccount())
                .amount(transfer.getAmount())
                .description(transfer.getDescription())
                .status(transfer.getStatus())
                .rejectionReason(transfer.getRejectionReason())
                .createdAt(transfer.getCreatedAt())
                .idempotencyKey(transfer.getIdempotencyKey())
                .build();
    }

    public Transfer toDomain() {
        return Transfer.builder()
                .id(id)
                .clientId(clientId)
                .sourceAccount(sourceAccount)
                .destinationAccount(destinationAccount)
                .amount(amount)
                .description(description)
                .status(status)
                .rejectionReason(rejectionReason)
                .createdAt(createdAt)
                .idempotencyKey(idempotencyKey)
                .build();
    }
}
