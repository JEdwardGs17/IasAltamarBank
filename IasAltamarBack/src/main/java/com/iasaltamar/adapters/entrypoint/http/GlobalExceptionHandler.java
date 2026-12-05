package com.iasaltamar.adapters.entrypoint.http;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.iasaltamar.core.domain.errors.IdempotencyConflictException;
import com.iasaltamar.core.domain.errors.UnauthorizedAccountException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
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
        Class<?> requestType = ex.getTarget() == null ? Object.class : ex.getTarget().getClass();
        List<ErrorResponse.InvalidField> fields = ex.getFieldErrors().stream()
                .map(error -> new ErrorResponse.InvalidField(jsonName(requestType, error), error.getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(ErrorResponse.invalidData(fields));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ErrorResponse> handleParameterValidation(HandlerMethodValidationException ex) {
        List<ErrorResponse.InvalidField> fields = ex.getParameterValidationResults().stream()
                .map(result -> new ErrorResponse.InvalidField(
                        requestName(result.getMethodParameter()),
                        result.getResolvableErrors().get(0).getDefaultMessage()))
                .toList();
        return ResponseEntity.badRequest().body(ErrorResponse.invalidData(fields));
    }

    @ExceptionHandler(MissingRequestValueException.class)
    public ResponseEntity<ErrorResponse> handleMissingValue(MissingRequestValueException ex) {
        if (CLIENT_HEADER.equals(ex.getName())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ErrorResponse.of("NO_AUTENTICADO", "Client is not authenticated"));
        }
        return ResponseEntity.badRequest()
                .body(ErrorResponse.invalidData(List.of(new ErrorResponse.InvalidField(ex.getName(), "Is required"))));
    }

    @ExceptionHandler(ServerWebInputException.class)
    public ResponseEntity<ErrorResponse> handleInvalidInput(ServerWebInputException ex) {
        return ResponseEntity.badRequest()
                .body(ErrorResponse.invalidData(List.of(new ErrorResponse.InvalidField(invalidField(ex), "Has an invalid format"))));
    }

    @ExceptionHandler(UnauthorizedAccountException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorizedAccount(UnauthorizedAccountException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of("CUENTA_NO_AUTORIZADA", "Account does not belong to the client"));
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorResponse.of("IDEMPOTENCIA_CONFLICTO", "Idempotency key was already used with different data"));
    }

    private static String jsonName(Class<?> requestType, FieldError error) {
        try {
            JsonProperty property = requestType.getDeclaredField(error.getField()).getAnnotation(JsonProperty.class);
            return property == null ? error.getField() : property.value();
        } catch (NoSuchFieldException e) {
            return error.getField();
        }
    }

    private static String requestName(MethodParameter parameter) {
        RequestParam requestParam = parameter.getParameterAnnotation(RequestParam.class);
        return requestParam == null ? parameter.getParameterName() : requestParam.value();
    }

    private static String invalidField(ServerWebInputException ex) {
        if (ex.getMostSpecificCause() instanceof JsonMappingException mapping && !mapping.getPath().isEmpty()) {
            return mapping.getPath().get(mapping.getPath().size() - 1).getFieldName();
        }
        if (ex.getMethodParameter() != null && ex.getMethodParameter().hasParameterAnnotation(RequestHeader.class)) {
            return ex.getMethodParameter().getParameterAnnotation(RequestHeader.class).value();
        }
        return "body";
    }
}
