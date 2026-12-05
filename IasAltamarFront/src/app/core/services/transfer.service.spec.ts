import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from '../../../environments/environment';
import { HISTORY_PAGE_SIZE, TransferService } from './transfer.service';

describe('TransferService', () => {
  const url = `${environment.apiUrl}/transferencias`;
  let service: TransferService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    service = TestBed.inject(TransferService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('sends the transfer with its Idempotency-Key', () => {
    const request = { sourceAccount: '4570018821', destinationAccount: '4570033307', amount: 250000, description: null };
    service.create(request, 'key-1').subscribe();

    const call = httpTesting.expectOne(url);
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toEqual(request);
    expect(call.request.headers.get('Idempotency-Key')).toBe('key-1');
    call.flush({});
  });

  it('asks for the history of the account with the cursor of the next page', () => {
    service.getHistory('4570018821', 'T-0003').subscribe();

    const call = httpTesting.expectOne((request) => request.url === url);
    expect(call.request.params.get('sourceAccount')).toBe('4570018821');
    expect(call.request.params.get('cursor')).toBe('T-0003');
    expect(call.request.params.get('limit')).toBe(String(HISTORY_PAGE_SIZE));
    call.flush({ items: [], nextCursor: null });
  });
});
