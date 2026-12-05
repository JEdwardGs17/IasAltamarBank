package com.iasaltamar.core.domain.model;

import com.iasaltamar.core.domain.errors.BusinessRuleException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

    private Account account(AccountStatus status, long balance) {
        return new Account("4570018821", "C-1001", AccountType.SAVINGS, "Nómina", status, balance);
    }

    @Test
    void withdrawAndDepositUpdateTheBalance() {
        Account account = account(AccountStatus.ACTIVE, 1_000_000);

        account.withdraw(300_000);
        account.deposit(50_000);

        assertThat(account.getBalance()).isEqualTo(750_000);
    }

    @Test
    void withdrawMoreThanTheBalanceIsRejected() {
        Account account = account(AccountStatus.ACTIVE, 15_400);

        assertThatThrownBy(() -> account.withdraw(15_401))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("reason").isEqualTo(RejectionReason.INSUFFICIENT_BALANCE);
        assertThat(account.getBalance()).isEqualTo(15_400);
    }

    @Test
    void onlyActiveAccountsAreActive() {
        assertThat(account(AccountStatus.ACTIVE, 0).isActive()).isTrue();
        assertThat(account(AccountStatus.BLOCKED, 0).isActive()).isFalse();
    }

    @Test
    void belongsOnlyToItsClient() {
        assertThat(account(AccountStatus.ACTIVE, 0).belongsTo("C-1001")).isTrue();
        assertThat(account(AccountStatus.ACTIVE, 0).belongsTo("C-2002")).isFalse();
    }
}
