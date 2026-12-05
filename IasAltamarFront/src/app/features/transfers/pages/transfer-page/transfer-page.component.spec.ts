import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { LOCALE_ID } from '@angular/core';
import { registerLocaleData } from '@angular/common';
import localeEsCo from '@angular/common/locales/es-CO';
import axe from 'axe-core';
import { clientIdInterceptor } from '../../../../core/interceptors/client-id.interceptor';
import { TransferPageComponent } from './transfer-page.component';

registerLocaleData(localeEsCo);

describe('TransferPageComponent', () => {
  let fixture: ComponentFixture<TransferPageComponent>;
  let httpTesting: HttpTestingController;

  const history = {
    items: [
      {
        id: 'T-0004', status: 'RECHAZADA', rejectionReason: 'CUENTA_DESTINO_NO_DISPONIBLE',
        sourceAccount: '4570018821', destinationAccount: 'XXXXXX1952', amount: 300000,
        description: null, createdAt: '2026-12-02T02:10:00Z',
      },
      {
        id: 'T-0003', status: 'APLICADA', rejectionReason: null,
        sourceAccount: '4570018821', destinationAccount: '4570026134', amount: 800000,
        description: null, createdAt: '2026-12-02T01:30:00Z',
      },
    ],
    nextCursor: 'T-0003',
  };

  const receipt = {
    id: 'T-0007', status: 'APLICADA', sourceAccount: '4570018821',
    destinationAccount: 'XXXXXX3307', amount: 250000, createdAt: '2026-12-03T15:04:05Z',
  };

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([clientIdInterceptor])),
        provideHttpClientTesting(),
        { provide: LOCALE_ID, useValue: 'es-CO' },
      ],
    });
    httpTesting = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(TransferPageComponent);
    document.body.appendChild(fixture.nativeElement);
    await fixture.whenStable();
    flushHistory(history);
  });

  afterEach(() => {
    httpTesting.verify();
    fixture.nativeElement.remove();
  });

  function flushHistory(page: object): void {
    httpTesting.expectOne((request) => request.method === 'GET').flush(page);
    fixture.detectChanges();
  }

  function fillAndSubmit(destination = '4570033307', amount = '250000'): void {
    const element: HTMLElement = fixture.nativeElement;
    const destinationChoice = element.querySelector<HTMLSelectElement>('#destinationChoice')!;
    destinationChoice.value = 'OTHER';
    destinationChoice.dispatchEvent(new Event('change'));
    fixture.detectChanges();
    type(element.querySelector('#destinationAccount')!, destination);
    type(element.querySelector('#amount')!, amount);
    element.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    fixture.detectChanges();
  }

  function type(input: HTMLInputElement, value: string): void {
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function postRequest() {
    return httpTesting.expectOne((request) => request.method === 'POST');
  }

  function text(): string {
    return fixture.nativeElement.textContent;
  }

  async function expectNoAccessibilityViolations(): Promise<void> {
    const results = await axe.run(fixture.nativeElement, { rules: { region: { enabled: false } } });
    expect(results.violations.map((violation) => `${violation.id}: ${violation.help}`)).toEqual([]);
  }

  it('lists the transfers of the selected account with third-party accounts masked', () => {
    expect(text()).toContain('Transferencias de la cuenta 4570018821');
    expect(text()).toContain('XXXXXX1952');
    expect(text()).toContain('La cuenta de destino no está disponible.');
    expect(text()).toContain('Cargar más');
  });

  it('has no accessibility violations', async () => {
    await expectNoAccessibilityViolations();
  });

  it('shows the receipt and moves the focus to it', async () => {
    fillAndSubmit();
    const post = postRequest();
    expect(post.request.headers.get('X-Cliente-Id')).toBe('C-1001');
    expect(post.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
    post.flush(receipt, { status: 201, statusText: 'Created' });
    flushHistory(history);
    await fixture.whenStable();

    expect(text()).toContain('Transferencia aplicada');
    expect(text()).toContain('T-0007');
    expect(text()).toContain('XXXXXX3307');
    expect(document.activeElement?.id).toBe('receipt-title');
    await expectNoAccessibilityViolations();
  });

  it('shows a business rejection as a general message', async () => {
    fillAndSubmit();
    postRequest().flush(
      { code: 'SALDO_INSUFICIENTE', message: 'Source account balance is not enough', fields: [] },
      { status: 422, statusText: 'Unprocessable Entity' },
    );
    flushHistory(history);

    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain(
      'El saldo de la cuenta de origen no es suficiente.',
    );
    await expectNoAccessibilityViolations();
  });

  it('shows the fields rejected by the server next to each field', async () => {
    fillAndSubmit();
    postRequest().flush(
      { code: 'DATOS_INVALIDOS', message: 'The request has invalid data', fields: [{ field: 'amount', message: 'Must be at least 1,000' }] },
      { status: 400, statusText: 'Bad Request' },
    );
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('#amount').getAttribute('aria-invalid')).toBe('true');
    expect(fixture.nativeElement.querySelector('#amount-error')).not.toBeNull();
    await expectNoAccessibilityViolations();
  });

  it('reuses the Idempotency-Key when the same transfer is sent again after no response', () => {
    fillAndSubmit();
    const first = postRequest();
    const firstKey = first.request.headers.get('Idempotency-Key');
    first.flush(null, { status: 0, statusText: 'Unknown Error' });
    fixture.detectChanges();
    expect(text()).toContain('No obtuvimos respuesta del banco');

    fixture.nativeElement.querySelector('button[type="submit"]').click();
    const second = postRequest();

    expect(second.request.headers.get('Idempotency-Key')).toBe(firstKey);
    second.flush(receipt, { status: 200, statusText: 'OK' });
    flushHistory(history);
  });

  it('loads the next page of the history with the cursor', () => {
    fixture.nativeElement.querySelector('.btn-secondary').click();

    const next = httpTesting.expectOne((request) => request.method === 'GET');
    expect(next.request.params.get('cursor')).toBe('T-0003');
    next.flush({ items: [], nextCursor: null });
  });
});
