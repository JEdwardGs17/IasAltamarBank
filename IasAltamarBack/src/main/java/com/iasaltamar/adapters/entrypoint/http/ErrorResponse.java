package com.iasaltamar.adapters.entrypoint.http;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.List;

public record ErrorResponse(
        @JsonProperty("codigo") String code,
        @JsonProperty("mensaje") String message,
        @JsonProperty("campos") List<InvalidField> fields
) {

    public record InvalidField(
            @JsonProperty("campo") String field,
            @JsonProperty("mensaje") String message
    ) {
    }

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, List.of());
    }

    public static ErrorResponse invalidData(List<InvalidField> fields) {
        return new ErrorResponse("DATOS_INVALIDOS", "The request has invalid data", fields);
    }

    public static ErrorResponse rejected(RejectionReason reason) {
        return of(codeOf(reason), messageOf(reason));
    }

    public static String codeOf(RejectionReason reason) {
        return switch (reason) {
            case SAME_ACCOUNT -> "MISMA_CUENTA";
            case SOURCE_ACCOUNT_UNAVAILABLE -> "CUENTA_ORIGEN_NO_DISPONIBLE";
            case DESTINATION_ACCOUNT_UNAVAILABLE -> "CUENTA_DESTINO_NO_DISPONIBLE";
            case INSUFFICIENT_BALANCE -> "SALDO_INSUFICIENTE";
            case DAILY_LIMIT_EXCEEDED -> "LIMITE_DIARIO_EXCEDIDO";
        };
    }

    private static String messageOf(RejectionReason reason) {
        return switch (reason) {
            case SAME_ACCOUNT -> "Source and destination accounts must be different";
            case SOURCE_ACCOUNT_UNAVAILABLE -> "Source account is not available";
            case DESTINATION_ACCOUNT_UNAVAILABLE -> "Destination account is not available";
            case INSUFFICIENT_BALANCE -> "Source account balance is not enough";
            case DAILY_LIMIT_EXCEEDED -> "Transfer exceeds the daily limit of COP 5,000,000";
        };
    }
}
