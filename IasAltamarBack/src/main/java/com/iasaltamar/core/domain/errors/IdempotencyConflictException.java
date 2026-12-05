package com.iasaltamar.core.domain.errors;

public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException() {
        super("Idempotency key already used with different data");
    }
}
