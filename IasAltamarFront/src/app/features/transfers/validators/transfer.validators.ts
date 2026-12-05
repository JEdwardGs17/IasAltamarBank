import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

export const ACCOUNT_NUMBER_PATTERN = /^\d{10}$/;
export const MIN_AMOUNT = 1000;
export const MAX_AMOUNT = 3000000;
export const DESCRIPTION_MAX_LENGTH = 60;

const CONTROL_CHARACTERS = /\p{Cc}/u;

export const differentAccountsValidator: ValidatorFn = (form: AbstractControl): ValidationErrors | null => {
  const { sourceAccount, destinationAccount } = form.value;
  return sourceAccount && sourceAccount === destinationAccount ? { sameAccount: true } : null;
};

export const noControlCharactersValidator: ValidatorFn = (control: AbstractControl): ValidationErrors | null =>
  CONTROL_CHARACTERS.test(control.value ?? '') ? { controlCharacters: true } : null;
