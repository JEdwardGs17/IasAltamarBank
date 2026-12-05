import { TestBed } from '@angular/core/testing';
import { CreateTransferRequest } from '../../../../core/models/transfer.model';
import { OTHER_DESTINATION, TransferFormComponent } from './transfer-form.component';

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
    component.form.patchValue({
      destinationChoice: OTHER_DESTINATION,
      destinationAccount: '4570033307',
      amount: 250000,
      description: '',
      ...values,
    });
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

    document.body.appendChild(fixture.nativeElement);
    fixture.componentInstance.submit();
    await fixture.whenStable();

    expect(emitted).toHaveLength(0);
    const destination: HTMLSelectElement = fixture.nativeElement.querySelector('#destinationChoice');
    expect(destination.getAttribute('aria-invalid')).toBe('true');
    expect(destination.getAttribute('aria-describedby')).toContain('destinationChoice-error');
    expect(document.activeElement).toBe(destination);
    fixture.nativeElement.remove();
  });

  it('offers the other own accounts and another Altamar account as destination', async () => {
    const fixture = await setup();
    const options = [...fixture.nativeElement.querySelectorAll('#destinationChoice option')].map(
      (option: HTMLOptionElement) => option.textContent?.trim(),
    );

    expect(options).toEqual(['Selecciona una cuenta', 'Gastos · 4570026134', 'Otra cuenta de Banco Altamar']);
  });

  it('uses an own account as destination without typing it', async () => {
    const { componentInstance: form } = await setup();
    const emitted: CreateTransferRequest[] = [];
    form.submitted.subscribe((request) => emitted.push(request));

    form.form.patchValue({ destinationChoice: '4570026134', amount: 100000 });
    form.selectDestination('4570026134');
    form.submit();

    expect(emitted[0].destinationAccount).toBe('4570026134');
  });

  it('asks for the account number only for another Altamar account', async () => {
    const fixture = await setup();
    expect(fixture.nativeElement.querySelector('#destinationAccount')).toBeNull();

    fixture.componentInstance.form.controls.destinationChoice.setValue(OTHER_DESTINATION);
    fixture.componentInstance.selectDestination(OTHER_DESTINATION);
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('#destinationAccount')).not.toBeNull();
  });

  it('shows the fields rejected by the server', async () => {
    const fixture = await setup();
    fixture.componentRef.setInput('serverFieldErrors', ['amount']);
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('#amount-error').textContent).toContain('$ 1.000');
  });
});
