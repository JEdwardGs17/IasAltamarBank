import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { environment } from '../../../environments/environment';
import { SessionService } from '../services/session.service';

export const clientIdInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith(environment.apiUrl)) {
    return next(request);
  }
  const clientId = inject(SessionService).session.clientId;
  return next(request.clone({ setHeaders: { 'X-Cliente-Id': clientId } }));
};
