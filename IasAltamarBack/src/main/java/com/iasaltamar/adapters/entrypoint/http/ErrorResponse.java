package com.iasaltamar.adapters.entrypoint.http;

import com.iasaltamar.core.domain.model.RejectionReason;

import java.util.List;

public record ErrorResponse(String codigo, String mensaje, List<Campo> campos) {

    public record Campo(String campo, String mensaje) {
    }

    public static ErrorResponse of(String codigo, String mensaje) {
        return new ErrorResponse(codigo, mensaje, List.of());
    }

    public static ErrorResponse invalidData(List<Campo> campos) {
        return new ErrorResponse("DATOS_INVALIDOS", "La solicitud tiene datos inválidos", campos);
    }

    public static ErrorResponse rejected(RejectionReason reason) {
        return switch (reason) {
            case SAME_ACCOUNT -> of("MISMA_CUENTA", "La cuenta de destino debe ser diferente a la de origen");
            case SOURCE_ACCOUNT_UNAVAILABLE -> of("CUENTA_ORIGEN_NO_DISPONIBLE", "La cuenta de origen no está disponible");
            case DESTINATION_ACCOUNT_UNAVAILABLE -> of("CUENTA_DESTINO_NO_DISPONIBLE", "La cuenta de destino no está disponible");
            case INSUFFICIENT_BALANCE -> of("SALDO_INSUFICIENTE", "El saldo de la cuenta de origen no es suficiente");
            case DAILY_LIMIT_EXCEEDED -> of("LIMITE_DIARIO_EXCEDIDO", "La transferencia supera el límite diario de COP 5.000.000");
        };
    }
}
