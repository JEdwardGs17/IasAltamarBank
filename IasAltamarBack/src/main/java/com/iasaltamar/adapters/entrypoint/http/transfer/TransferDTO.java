package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.fasterxml.jackson.annotation.JsonProperty;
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
import org.springframework.web.bind.annotation.BindParam;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class TransferDTO {

    private static final String ACCOUNT_NUMBER = "\\d{10}";

    private TransferDTO() {
    }

    public record Request(
            @JsonProperty("cuentaOrigen")
            @NotNull(message = "Is required")
            @Pattern(regexp = ACCOUNT_NUMBER, message = "Must have 10 digits")
            String sourceAccount,

            @JsonProperty("cuentaDestino")
            @NotNull(message = "Is required")
            @Pattern(regexp = ACCOUNT_NUMBER, message = "Must have 10 digits")
            String destinationAccount,

            @JsonProperty("monto")
            @NotNull(message = "Is required")
            @Min(value = TransferConstants.MIN_AMOUNT, message = "Must be at least 1,000")
            @Max(value = TransferConstants.MAX_AMOUNT, message = "Must be at most 3,000,000")
            Long amount,

            @JsonProperty("descripcion")
            @Size(max = 60, message = "Must have at most 60 characters")
            @Pattern(regexp = "[^\\p{Cc}]*", message = "Must not contain control characters")
            String description
    ) {

        public Transfer toDomain(String clientId, UUID idempotencyKey) {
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

    public record Query(
            @BindParam("cuentaOrigen")
            @NotNull(message = "Is required")
            @Pattern(regexp = ACCOUNT_NUMBER, message = "Must have 10 digits")
            String sourceAccount,

            @Pattern(regexp = "T-\\d{4,18}", message = "Is not a valid cursor")
            String cursor,

            @BindParam("limite")
            @Min(value = 1, message = "Must be at least 1")
            @Max(value = PaginationConstants.MAX_PAGE_SIZE, message = "Must be at most 100")
            Integer limit
    ) {

        public Long cursorId() {
            return cursor == null ? null : Long.valueOf(cursor.substring(2));
        }

        public int pageSize() {
            return limit == null ? PaginationConstants.DEFAULT_PAGE_SIZE : limit;
        }
    }

    public record Response(
            @JsonProperty("id") String id,
            @JsonProperty("estado") String status,
            @JsonProperty("cuentaOrigen") String sourceAccount,
            @JsonProperty("cuentaDestino") String destinationAccount,
            @JsonProperty("monto") long amount,
            @JsonProperty("creadaEn") Instant createdAt
    ) {

        public static Response fromDomain(Transfer transfer) {
            return new Response(
                    formatId(transfer.getId()),
                    statusName(transfer.getStatus()),
                    transfer.getSourceAccount(),
                    transfer.getDestinationAccount(),
                    transfer.getAmount(),
                    transfer.getCreatedAt()
            );
        }
    }

    public record Item(
            @JsonProperty("id") String id,
            @JsonProperty("estado") String status,
            @JsonProperty("motivo") String rejectionReason,
            @JsonProperty("cuentaOrigen") String sourceAccount,
            @JsonProperty("cuentaDestino") String destinationAccount,
            @JsonProperty("monto") long amount,
            @JsonProperty("descripcion") String description,
            @JsonProperty("creadaEn") Instant createdAt
    ) {

        public static Item fromDomain(Transfer transfer) {
            return new Item(
                    formatId(transfer.getId()),
                    statusName(transfer.getStatus()),
                    transfer.getRejectionReason() == null ? null : ErrorResponse.codeOf(transfer.getRejectionReason()),
                    transfer.getSourceAccount(),
                    transfer.getDestinationAccount(),
                    transfer.getAmount(),
                    transfer.getDescription(),
                    transfer.getCreatedAt()
            );
        }
    }

    public record Page(
            @JsonProperty("items") List<Item> items,
            @JsonProperty("siguienteCursor") String nextCursor
    ) {

        public static Page fromDomain(TransferPage page) {
            return new Page(
                    page.items().stream().map(Item::fromDomain).toList(),
                    page.nextCursor() == null ? null : formatId(page.nextCursor())
            );
        }
    }

    static String formatId(Long id) {
        return String.format("T-%04d", id);
    }

    static String statusName(TransferStatus status) {
        return switch (status) {
            case APPLIED -> "APLICADA";
            case REJECTED -> "RECHAZADA";
        };
    }
}
