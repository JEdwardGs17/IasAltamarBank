package com.iasaltamar.adapters.repository.account;

import com.iasaltamar.core.domain.model.Account;
import com.iasaltamar.core.domain.model.AccountStatus;
import com.iasaltamar.core.domain.model.AccountType;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("accounts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AccountEntity {

    @Id
    private String number;

    @Column("client_id")
    private String clientId;

    private AccountType type;

    private String alias;

    private AccountStatus status;

    private long balance;

    public static AccountEntity fromDomain(Account account) {
        return new AccountEntity(
                account.getNumber(),
                account.getClientId(),
                account.getType(),
                account.getAlias(),
                account.getStatus(),
                account.getBalance()
        );
    }

    public Account toDomain() {
        return new Account(number, clientId, type, alias, status, balance);
    }
}
