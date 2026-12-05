import { TestBed } from '@angular/core/testing';
import { HttpClient, HttpErrorResponse, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { RESPONSE_TIMEOUT_MS, RETRY_DELAY_MS, retryInterceptor } from './retry.interceptor';

describe('retryInterceptor', () => {
  const url = '/v1/transferencias';
  let http: HttpClient;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([retryInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
    vi.useRealTimers();
  });

  function unavailable(): void {
    httpTesting.expectOne(url).flush(null, { status: 503, statusText: 'Service Unavailable' });
  }

  it('retries twice on 503 and then reports the error', () => {
    let error: HttpErrorResponse | undefined;
    http.post(url, {}).subscribe({ error: (e) => (error = e) });

    unavailable();
    vi.advanceTimersByTime(RETRY_DELAY_MS);
    unavailable();
    vi.advanceTimersByTime(RETRY_DELAY_MS * 2);
    unavailable();

    expect(error?.status).toBe(503);
  });

  it('keeps the same request, so the Idempotency-Key does not change between retries', () => {
    http.post(url, {}, { headers: { 'Idempotency-Key': 'key-1' } }).subscribe();

    unavailable();
    vi.advanceTimersByTime(RETRY_DELAY_MS);

    const retried = httpTesting.expectOne(url);
    expect(retried.request.headers.get('Idempotency-Key')).toBe('key-1');
    retried.flush({});
  });

  it('retries when there is no response after 8 seconds', () => {
    let body: unknown;
    http.get(url).subscribe((value) => (body = value));

    httpTesting.expectOne(url);
    vi.advanceTimersByTime(RESPONSE_TIMEOUT_MS + RETRY_DELAY_MS);
    httpTesting.expectOne(url).flush({ ok: true });

    expect(body).toEqual({ ok: true });
  });

  it('does not retry business errors', () => {
    let error: HttpErrorResponse | undefined;
    http.post(url, {}).subscribe({ error: (e) => (error = e) });

    httpTesting.expectOne(url).flush({ code: 'SALDO_INSUFICIENTE' }, { status: 422, statusText: 'Unprocessable' });
    vi.advanceTimersByTime(RETRY_DELAY_MS * 3);

    expect(error?.status).toBe(422);
  });
});
