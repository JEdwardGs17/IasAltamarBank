import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { environment } from '../../../environments/environment';
import { clientIdInterceptor } from './client-id.interceptor';

describe('clientIdInterceptor', () => {
  let http: HttpClient;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(withInterceptors([clientIdInterceptor])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => httpTesting.verify());

  it('adds the session client to API requests', () => {
    http.get(`${environment.apiUrl}/transferencias`).subscribe();

    const request = httpTesting.expectOne(`${environment.apiUrl}/transferencias`);
    expect(request.request.headers.get('X-Cliente-Id')).toBe('C-1001');
    request.flush({});
  });

  it('does not send the client to other hosts', () => {
    http.get('https://example.com/data').subscribe();

    const request = httpTesting.expectOne('https://example.com/data');
    expect(request.request.headers.has('X-Cliente-Id')).toBe(false);
    request.flush({});
  });
});
