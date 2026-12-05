package com.iasaltamar.core.domain.model;

import com.iasaltamar.core.domain.constants.TransferConstants;
import com.iasaltamar.core.domain.errors.BusinessRuleException;
import lombok.Builder;
import lombok.Value;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Value
@Builder(toBuilder = true)
public class Transfer {

    private static final int VISIBLE_DIGITS = 4;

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

    public void validateDifferentAccounts() {
        if (sourceAccount.equals(destinationAccount)) {
            throw new BusinessRuleException(RejectionReason.SAME_ACCOUNT);
        }
    }

    public void validateDailyLimit(long appliedToday) {
        if (appliedToday + amount > TransferConstants.DAILY_LIMIT) {
            throw new BusinessRuleException(RejectionReason.DAILY_LIMIT_EXCEEDED);
        }
    }

    public boolean isSameRequestAs(Transfer other) {
        return sourceAccount.equals(other.sourceAccount)
                && destinationAccount.equals(other.destinationAccount)
                && amount == other.amount
                && Objects.equals(description, other.description);
    }

    public boolean isApplied() {
        return status == TransferStatus.APPLIED;
    }

    public Transfer apply(Instant now) {
        return toBuilder()
                .status(TransferStatus.APPLIED)
                .createdAt(now)
                .build();
    }

    public Transfer reject(RejectionReason reason, Instant now) {
        return toBuilder()
                .status(TransferStatus.REJECTED)
                .rejectionReason(reason)
                .createdAt(now)
                .build();
    }

    public Transfer maskDestination() {
        int hidden = destinationAccount.length() - VISIBLE_DIGITS;
        return toBuilder()
                .destinationAccount("X".repeat(hidden) + destinationAccount.substring(hidden))
                .build();
    }
}
