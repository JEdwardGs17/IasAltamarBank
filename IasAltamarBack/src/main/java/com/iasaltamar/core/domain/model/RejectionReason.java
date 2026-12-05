package com.iasaltamar.core.domain.model;

public enum RejectionReason {
    SAME_ACCOUNT,
    SOURCE_ACCOUNT_UNAVAILABLE,
    DESTINATION_ACCOUNT_UNAVAILABLE,
    INSUFFICIENT_BALANCE,
    DAILY_LIMIT_EXCEEDED
}
