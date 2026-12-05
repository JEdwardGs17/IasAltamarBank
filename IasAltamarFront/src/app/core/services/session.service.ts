import { Injectable } from '@angular/core';
import { ClientSession } from '../models/session.model';

@Injectable({ providedIn: 'root' })
export class SessionService {
  readonly session: ClientSession = {
    clientId: 'C-1001',
    accounts: [
      { number: '4570018821', alias: 'Nómina' },
      { number: '4570026134', alias: 'Gastos' },
    ],
  };

  isOwnAccount(accountNumber: string): boolean {
    return this.session.accounts.some((account) => account.number === accountNumber);
  }
}
