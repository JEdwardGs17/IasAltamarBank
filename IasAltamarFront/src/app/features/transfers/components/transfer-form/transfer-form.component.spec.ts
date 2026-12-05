import { TestBed } from '@angular/core/testing';
import { CreateTransferRequest } from '../../../../core/models/transfer.model';
import { TransferFormComponent } from './transfer-form.component';

describe('TransferFormComponent', () => {
  async function setup() {
    const fixture = TestBed.createComponent(TransferFormComponent);
    fixture.componentRef.setInput('accounts', [
      { number: '4570018821', alias: 'Nómina' },
      { number: '4570026134', alias: 'Gastos' },
    ]);
    fixture.componentRef.setInput('selectedSource', '4570018821');
    await fixture.whenStable();
    return fixture;
  }

  function fill(component: TransferFormComponent, values: Partial<Record<string, unknown>>) {
    component.form.patchValue({ destinationAccount: '4570033307', amount: 250000, description: '', ...values });
  }

  it('applies the same format rules as the server', async () => {
    const { componentInstance: form } = await setup();

    fill(form, { destinationAccount: '123' });
    expect(form.form.controls.destinationAccount.hasError('pattern')).toBe(true);

    fill(form, { amount: 999 });
    expect(form.form.controls.amount.hasError('min')).toBe(true);

    fill(form, { amount: 3000001 });
    expect(form.form.controls.amount.hasError('max')).toBe(true);

    fill(form, { description: 'x'.repeat(61) });
    expect(form.form.controls.description.hasError('maxlength')).toBe(true);

    fill(form, { destinationAccount: '4570018821' });
    expect(form.form.hasError('sameAccount')).toBe(true);
  });

  it('emits the request with a trimmed description', async () => {
    const { componentInstance: form } = await setup();
    const emitted: CreateTransferRequest[] = [];
    form.submitted.subscribe((request) => emitted.push(request));

    fill(form, { description: '  Arriendo diciembre  ' });
    form.submit();

    expect(emitted).toEqual([
      { sourceAccount: '4570018821', destinationAccount: '4570033307', amount: 250000, description: 'Arriendo diciembre' },
    ]);
  });

  it('does not emit an invalid form and marks its fields', async () => {
    const fixture = await setup();
    const emitted: CreateTransferRequest[] = [];
    fixture.componentInstance.submitted.subscribe((request) => emitted.push(request));

    fixture.componentInstance.submit();
    await fixture.whenStable();

    expect(emitted).toHaveLength(0);
    const destination: HTMLInputElement = fixture.nativeElement.querySelector('#destinationAccount');
    expect(destination.getAttribute('aria-invalid')).toBe('true');
    expect(destination.getAttribute('aria-describedby')).toContain('destinationAccount-error');
    expect(document.activeElement).toBe(destination);
  });

  it('shows the fields rejected by the server', async () => {
    const fixture = await setup();
    fixture.componentRef.setInput('serverFieldErrors', ['amount']);
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('#amount-error').textContent).toContain('$ 1.000');
  });
});
