import { Component, OnInit, inject, input, output } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { OwnAccount } from '../../../../core/models/session.model';
import { CreateTransferRequest } from '../../../../core/models/transfer.model';
import { IconComponent } from '../../../../shared/components/icon/icon.component';
import { AmountInputDirective } from '../../../../shared/directives/amount-input.directive';
import { FIELD_ERROR_MESSAGES } from '../../transfer-messages';
import {
  ACCOUNT_NUMBER_PATTERN,
  DESCRIPTION_MAX_LENGTH,
  MAX_AMOUNT,
  MIN_AMOUNT,
  differentAccountsValidator,
  noControlCharactersValidator,
} from '../../validators/transfer.validators';

type TransferField = 'sourceAccount' | 'destinationChoice' | 'destinationAccount' | 'amount' | 'description';

const FIELD_ORDER: TransferField[] = ['sourceAccount', 'destinationChoice', 'destinationAccount', 'amount', 'description'];

export const OTHER_DESTINATION = 'OTHER';

@Component({
  selector: 'app-transfer-form',
  imports: [ReactiveFormsModule, AmountInputDirective, IconComponent],
  templateUrl: './transfer-form.component.html',
})
export class TransferFormComponent implements OnInit {
  readonly accounts = input.required<OwnAccount[]>();
  readonly selectedSource = input.required<string>();
  readonly processing = input(false);
  readonly serverFieldErrors = input<string[]>([]);
  readonly submitted = output<CreateTransferRequest>();
  readonly sourceAccountChange = output<string>();

  protected readonly descriptionMaxLength = DESCRIPTION_MAX_LENGTH;
  protected readonly otherDestination = OTHER_DESTINATION;

  private readonly fb = inject(NonNullableFormBuilder);

  readonly form = this.fb.group(
    {
      sourceAccount: ['', Validators.required],
      destinationChoice: ['', Validators.required],
      destinationAccount: ['', [Validators.required, Validators.pattern(ACCOUNT_NUMBER_PATTERN)]],
      amount: this.fb.control<number | null>(null, [
        Validators.required,
        Validators.min(MIN_AMOUNT),
        Validators.max(MAX_AMOUNT),
      ]),
      description: ['', [Validators.maxLength(DESCRIPTION_MAX_LENGTH), noControlCharactersValidator]],
    },
    { validators: differentAccountsValidator },
  );

  ngOnInit(): void {
    this.form.controls.sourceAccount.setValue(this.selectedSource());
  }

  get isOtherDestination(): boolean {
    return this.form.controls.destinationChoice.value === OTHER_DESTINATION;
  }

  selectSource(accountNumber: string): void {
    if (this.form.controls.destinationChoice.value === accountNumber) {
      this.form.patchValue({ destinationChoice: '', destinationAccount: '' });
    }
    this.sourceAccountChange.emit(accountNumber);
  }

  selectDestination(choice: string): void {
    this.form.controls.destinationAccount.setValue(choice === OTHER_DESTINATION ? '' : choice);
    this.form.controls.destinationAccount.markAsUntouched();
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.focusFirstInvalidField();
      return;
    }
    const { sourceAccount, destinationAccount, amount, description } = this.form.getRawValue();
    this.submitted.emit({
      sourceAccount,
      destinationAccount,
      amount: Number(amount),
      description: description.trim() || null,
    });
  }

  clearTransferData(): void {
    this.form.reset({ sourceAccount: this.form.controls.sourceAccount.value });
  }

  destinationOptions(): OwnAccount[] {
    return this.accounts().filter((account) => account.number !== this.form.controls.sourceAccount.value);
  }

  hasError(field: TransferField): boolean {
    const serverField = field === 'destinationChoice' && !this.isOtherDestination ? 'destinationAccount' : field;
    return this.clientError(field) || this.serverFieldErrors().includes(serverField);
  }

  errorMessage(field: TransferField): string {
    if (field === 'destinationChoice') {
      return 'Selecciona la cuenta de destino.';
    }
    if (field === 'destinationAccount' && this.form.hasError('sameAccount')) {
      return 'La cuenta de destino debe ser diferente a la cuenta de origen.';
    }
    return FIELD_ERROR_MESSAGES[field];
  }

  describedBy(field: TransferField): string {
    return this.hasError(field) ? `${field}-hint ${field}-error` : `${field}-hint`;
  }

  private clientError(field: TransferField): boolean {
    if (field === 'destinationAccount' && !this.isOtherDestination) {
      return false;
    }
    const control = this.form.controls[field];
    const sameAccount = field === 'destinationAccount' && this.form.hasError('sameAccount');
    return control.touched && (control.invalid || sameAccount);
  }

  private focusFirstInvalidField(): void {
    const firstInvalid = FIELD_ORDER.find((field) => this.hasError(field));
    if (firstInvalid) {
      document.getElementById(firstInvalid)?.focus();
    }
  }
}
