package com.iasaltamar.core.domain.errors;

import com.iasaltamar.core.domain.model.RejectionReason;
import lombok.Getter;

@Getter
public class BusinessRuleException extends RuntimeException {

    private final RejectionReason reason;

    public BusinessRuleException(RejectionReason reason) {
        super(reason.name());
        this.reason = reason;
    }
}
