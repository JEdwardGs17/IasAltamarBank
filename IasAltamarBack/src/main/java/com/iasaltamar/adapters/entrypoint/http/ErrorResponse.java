package com.iasaltamar.adapters.entrypoint.http;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.List;

public record ErrorResponse(String code, String message, List<InvalidField> fields) {

    public record InvalidField(String field, String message) {
    }

    public static ErrorResponse of(String code, String message) {
        return new ErrorResponse(code, message, List.of());
    }

    public static ErrorResponse invalidData(List<InvalidField> fields) {
        return new ErrorResponse("DATOS_INVALIDOS", "The request has invalid data", fields);
    }

    public static ErrorResponse fromRejection(RejectionReason reason) {
        return of(rejectionCode(reason), rejectionMessage(reason));
    }

    public static String rejectionCode(RejectionReason reason) {
        return switch (reason) {
            case SAME_ACCOUNT -> "MISMA_CUENTA";
            case SOURCE_ACCOUNT_UNAVAILABLE -> "CUENTA_ORIGEN_NO_DISPONIBLE";
            case DESTINATION_ACCOUNT_UNAVAILABLE -> "CUENTA_DESTINO_NO_DISPONIBLE";
            case INSUFFICIENT_BALANCE -> "SALDO_INSUFICIENTE";
            case DAILY_LIMIT_EXCEEDED -> "LIMITE_DIARIO_EXCEDIDO";
        };
    }

    private static String rejectionMessage(RejectionReason reason) {
        return switch (reason) {
            case SAME_ACCOUNT -> "Source and destination accounts must be different";
            case SOURCE_ACCOUNT_UNAVAILABLE -> "Source account is not available";
            case DESTINATION_ACCOUNT_UNAVAILABLE -> "Destination account is not available";
            case INSUFFICIENT_BALANCE -> "Source account balance is not enough";
            case DAILY_LIMIT_EXCEEDED -> "Transfer exceeds the daily limit of COP 5,000,000";
        };
    }
}
