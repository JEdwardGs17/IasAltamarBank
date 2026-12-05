import { Pipe, PipeTransform, inject } from '@angular/core';
import { SessionService } from '../../core/services/session.service';

const VISIBLE_DIGITS = 4;

@Pipe({ name: 'maskedAccount' })
export class MaskedAccountPipe implements PipeTransform {
  private readonly session = inject(SessionService);

  transform(accountNumber: string): string {
    if (this.session.isOwnAccount(accountNumber)) {
      return accountNumber;
    }
    const hidden = accountNumber.length - VISIBLE_DIGITS;
    return 'X'.repeat(hidden) + accountNumber.slice(hidden);
  }
}
