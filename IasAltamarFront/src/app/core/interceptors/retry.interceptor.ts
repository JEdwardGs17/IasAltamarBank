import { HttpErrorResponse, HttpInterceptorFn, HttpStatusCode } from '@angular/common/http';
import { TimeoutError, retry, throwError, timeout, timer } from 'rxjs';

export const RESPONSE_TIMEOUT_MS = 8000;
export const MAX_RETRIES = 2;
export const RETRY_DELAY_MS = 1000;

export const retryInterceptor: HttpInterceptorFn = (request, next) =>
  next(request).pipe(
    timeout(RESPONSE_TIMEOUT_MS),
    retry({
      count: MAX_RETRIES,
      delay: (error, attempt) =>
        isRetryable(error) ? timer(RETRY_DELAY_MS * attempt) : throwError(() => error),
    }),
  );

export function isRetryable(error: unknown): boolean {
  if (error instanceof TimeoutError) {
    return true;
  }
  return (
    error instanceof HttpErrorResponse &&
    (error.status === 0 || error.status === HttpStatusCode.ServiceUnavailable)
  );
}
