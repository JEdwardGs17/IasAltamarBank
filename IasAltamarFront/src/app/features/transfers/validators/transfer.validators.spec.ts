import { FormControl, FormGroup } from '@angular/forms';
import { differentAccountsValidator, noControlCharactersValidator } from './transfer.validators';

describe('transfer validators', () => {
  const accounts = (source: string, destination: string) =>
    new FormGroup(
      { sourceAccount: new FormControl(source), destinationAccount: new FormControl(destination) },
      { validators: differentAccountsValidator },
    );

  it('rejects the same source and destination account', () => {
    expect(accounts('4570018821', '4570018821').hasError('sameAccount')).toBe(true);
    expect(accounts('4570018821', '4570033307').hasError('sameAccount')).toBe(false);
  });

  it('rejects control characters like the server', () => {
    expect(noControlCharactersValidator(new FormControl('Arriendo\ndiciembre'))).toEqual({ controlCharacters: true });
    expect(noControlCharactersValidator(new FormControl('Arriendo\tdiciembre'))).toEqual({ controlCharacters: true });
    expect(noControlCharactersValidator(new FormControl('Arriendo diciembre ñ'))).toBeNull();
  });
});
