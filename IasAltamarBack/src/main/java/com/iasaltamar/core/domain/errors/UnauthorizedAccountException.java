package com.iasaltamar.core.domain.errors;

public class UnauthorizedAccountException extends RuntimeException {

    public UnauthorizedAccountException() {
        super("Source account does not belong to the client");
    }
}
