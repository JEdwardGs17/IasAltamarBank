package com.iasaltamar.core.domain.model;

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
}
