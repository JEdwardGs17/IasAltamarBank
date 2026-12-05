import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  CreateTransferRequest,
  TransferHistoryPage,
  TransferReceipt,
} from '../models/transfer.model';

export const HISTORY_PAGE_SIZE = 10;

@Injectable({ providedIn: 'root' })
export class TransferService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = `${environment.apiUrl}/transferencias`;

  create(request: CreateTransferRequest, idempotencyKey: string): Observable<TransferReceipt> {
    return this.http.post<TransferReceipt>(this.baseUrl, request, {
      headers: { 'Idempotency-Key': idempotencyKey },
    });
  }

  getHistory(sourceAccount: string, cursor: string | null): Observable<TransferHistoryPage> {
    let params = new HttpParams().set('sourceAccount', sourceAccount).set('limit', HISTORY_PAGE_SIZE);
    if (cursor) {
      params = params.set('cursor', cursor);
    }
    return this.http.get<TransferHistoryPage>(this.baseUrl, { params });
  }
}
