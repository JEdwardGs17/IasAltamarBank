package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.iasaltamar.core.domain.constants.TransferConstants;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.domain.model.TransferStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class TransferDto {

    private static final String ACCOUNT_NUMBER = "\\d{10}";

    private TransferDto() {
    }

    public record Request(
            @NotNull(message = "Es obligatoria")
            @Pattern(regexp = ACCOUNT_NUMBER, message = "Debe tener 10 dígitos")
            String cuentaOrigen,

            @NotNull(message = "Es obligatoria")
            @Pattern(regexp = ACCOUNT_NUMBER, message = "Debe tener 10 dígitos")
            String cuentaDestino,

            @NotNull(message = "Es obligatorio")
            @Min(value = TransferConstants.MIN_AMOUNT, message = "Debe ser mínimo 1.000")
            @Max(value = TransferConstants.MAX_AMOUNT, message = "Debe ser máximo 3.000.000")
            Long monto,

            @Size(max = 60, message = "Debe tener máximo 60 caracteres")
            @Pattern(regexp = "[^\\p{Cc}]*", message = "No puede tener caracteres de control")
            String descripcion
    ) {

        public Transfer toDomain(String clientId, UUID idempotencyKey) {
            return Transfer.builder()
                    .clientId(clientId)
                    .idempotencyKey(idempotencyKey)
                    .sourceAccount(cuentaOrigen)
                    .destinationAccount(cuentaDestino)
                    .amount(monto)
                    .description(descripcion)
                    .build();
        }
    }

    public record Response(
            String id,
            String estado,
            String cuentaOrigen,
            String cuentaDestino,
            long monto,
            Instant creadaEn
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
