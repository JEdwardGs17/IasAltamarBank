package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.iasaltamar.adapters.entrypoint.http.ErrorResponse;
import com.iasaltamar.core.domain.constants.PaginationConstants;
import com.iasaltamar.core.domain.constants.TransferConstants;
import com.iasaltamar.core.domain.dto.TransferPage;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class TransferDTO {

    private static final String ACCOUNT_NUMBER_PATTERN = "\\d{10}";
    private static final String TRANSFER_ID_PATTERN = "T-\\d{4,18}";

    private TransferDTO() {
    }

    public record CreateTransferRequest(
            @NotNull(message = "Is required")
            @Pattern(regexp = ACCOUNT_NUMBER_PATTERN, message = "Must have 10 digits")
            String sourceAccount,

            @NotNull(message = "Is required")
            @Pattern(regexp = ACCOUNT_NUMBER_PATTERN, message = "Must have 10 digits")
            String destinationAccount,

            @NotNull(message = "Is required")
            @Min(value = TransferConstants.MIN_AMOUNT, message = "Must be at least 1,000")
            @Max(value = TransferConstants.MAX_AMOUNT, message = "Must be at most 3,000,000")
            Long amount,

            @Size(max = 60, message = "Must have at most 60 characters")
            @Pattern(regexp = "[^\\p{Cc}]*", message = "Must not contain control characters")
            String description
    ) {

        public Transfer toTransfer(String clientId, UUID idempotencyKey) {
            return Transfer.builder()
                    .clientId(clientId)
                    .idempotencyKey(idempotencyKey)
                    .sourceAccount(sourceAccount)
                    .destinationAccount(destinationAccount)
                    .amount(amount)
                    .description(description)
                    .build();
        }
    }

    public record TransferReceiptResponse(
            String id,
            String status,
            String sourceAccount,
            String destinationAccount,
            long amount,
            Instant createdAt
    ) {

        public static TransferReceiptResponse fromTransfer(Transfer transfer) {
            return new TransferReceiptResponse(
                    formatTransferId(transfer.getId()),
                    toContractStatus(transfer.getStatus()),
                    transfer.getSourceAccount(),
                    transfer.getDestinationAccount(),
                    transfer.getAmount(),
                    transfer.getCreatedAt()
            );
        }
    }

    public record TransferHistoryFilter(
            @NotNull(message = "Is required")
            @Pattern(regexp = ACCOUNT_NUMBER_PATTERN, message = "Must have 10 digits")
            String sourceAccount,

            @Pattern(regexp = TRANSFER_ID_PATTERN, message = "Is not a valid cursor")
            String cursor,

            @Min(value = 1, message = "Must be at least 1")
            @Max(value = PaginationConstants.MAX_PAGE_SIZE, message = "Must be at most 100")
            Integer limit
    ) {

        public Long cursorTransferId() {
            return cursor == null ? null : Long.valueOf(cursor.substring(2));
        }

        public int pageSizeOrDefault() {
            return limit == null ? PaginationConstants.DEFAULT_PAGE_SIZE : limit;
        }
    }

    public record TransferHistoryItem(
            String id,
            String status,
            String rejectionReason,
            String sourceAccount,
            String destinationAccount,
            long amount,
            String description,
            Instant createdAt
    ) {

        public static TransferHistoryItem fromTransfer(Transfer transfer) {
            return new TransferHistoryItem(
                    formatTransferId(transfer.getId()),
                    toContractStatus(transfer.getStatus()),
                    transfer.getRejectionReason() == null ? null : ErrorResponse.rejectionCode(transfer.getRejectionReason()),
                    transfer.getSourceAccount(),
                    transfer.getDestinationAccount(),
                    transfer.getAmount(),
                    transfer.getDescription(),
                    transfer.getCreatedAt()
            );
        }
    }

    public record TransferHistoryPage(List<TransferHistoryItem> items, String nextCursor) {

        public static TransferHistoryPage fromTransferPage(TransferPage page) {
            return new TransferHistoryPage(
                    page.items().stream().map(TransferHistoryItem::fromTransfer).toList(),
                    page.nextCursor() == null ? null : formatTransferId(page.nextCursor())
            );
        }
    }

    private static String formatTransferId(Long id) {
        return String.format("T-%04d", id);
    }

    private static String toContractStatus(TransferStatus status) {
        return switch (status) {
            case APPLIED -> "APLICADA";
            case REJECTED -> "RECHAZADA";
        };
    }
}
