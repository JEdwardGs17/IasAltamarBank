package com.iasaltamar.adapters.entrypoint.http;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.iasaltamar.core.domain.errors.IdempotencyConflictException;
import com.iasaltamar.core.domain.errors.UnauthorizedAccountException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.server.MissingRequestValueException;
import org.springframework.web.server.ServerWebInputException;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final String CLIENT_HEADER = "X-Cliente-Id";

    @ExceptionHandler(WebExchangeBindException.class)
    public ResponseEntity<ErrorResponse> handleValidation(WebExchangeBindException ex) {
        List<ErrorResponse.Campo> campos = ex.getFieldErrors().stream()
                .map(error -> new ErrorResponse.Campo(error.getField(), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(ErrorResponse.invalidData(campos));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleParameterValidation(HandlerMethodValidationException ex) {
        List<ErrorResponse.Campo> campos = ex.getParameterValidationResults().stream()
                .map(result -> new ErrorResponse.Campo(
                        result.getMethodParameter().getParameterName(),
                        result.getResolvableErrors().get(0).getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(ErrorResponse.invalidData(campos));
    }

    @ExceptionHandler(MissingRequestValueException.class)
    public ResponseEntity<ErrorResponse> handleMissingValue(MissingRequestValueException ex) {
        if (CLIENT_HEADER.equals(ex.getName())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ErrorResponse.of("NO_AUTENTICADO", "El cliente no está autenticado"));
        }
        return ResponseEntity.badRequest()
                .body(ErrorResponse.invalidData(List.of(new ErrorResponse.Campo(ex.getName(), "Es obligatorio"))));
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ErrorResponse> handleInvalidInput(ServerWebInputException ex) {
        return ResponseEntity.badRequest()
                .body(ErrorResponse.invalidData(List.of(new ErrorResponse.Campo(invalidField(ex), "Tiene un formato inválido"))));
    }

    @ExceptionHandler(UnauthorizedAccountException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorizedAccount(UnauthorizedAccountException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of("CUENTA_NO_AUTORIZADA", "La cuenta de origen no pertenece al cliente"));
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of("IDEMPOTENCIA_CONFLICTO", "La clave de idempotencia ya se usó con otros datos"));
    }

    private static String invalidField(ServerWebInputException ex) {
        if (ex.getMostSpecificCause() instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
            return mapping.getPath().get(mapping.getPath().size() - 1).getFieldName();
        }
        if (ex.getMethodParameter() != null && ex.getMethodParameter().hasParameterAnnotation(RequestHeader.class)) {
            return ex.getMethodParameter().getParameterAnnotation(RequestHeader.class).value();
        }
        return "cuerpo";
    }
}
