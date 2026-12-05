package com.iasaltamar.core.domain.model;

import com.iasaltamar.core.domain.errors.BusinessRuleException;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Account {

    private String number;
    private String clientId;
    private AccountType type;
    private String alias;
    private AccountStatus status;
    private long balance;

    public boolean belongsTo(String clientId) {
        return this.clientId.equals(clientId);
    }

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public void withdraw(long amount) {
        if (amount > balance) {
            throw new BusinessRuleException(RejectionReason.INSUFFICIENT_BALANCE);
        }
        balance -= amount;
    }

    public void deposit(long amount) {
        balance += amount;
    }
}
