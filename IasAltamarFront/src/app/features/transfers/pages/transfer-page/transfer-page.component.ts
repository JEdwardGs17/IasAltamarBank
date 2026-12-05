import { Component, OnInit, inject, signal, viewChild } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';
import { ApiError } from '../../../../core/models/api-error.model';
import {
  CreateTransferRequest,
  TransferHistoryItem,
  TransferReceipt,
} from '../../../../core/models/transfer.model';
import { isRetryable } from '../../../../core/interceptors/retry.interceptor';
import { SessionService } from '../../../../core/services/session.service';
import { TransferService } from '../../../../core/services/transfer.service';
import { TransferFormComponent } from '../../components/transfer-form/transfer-form.component';
import { TransferHistoryComponent } from '../../components/transfer-history/transfer-history.component';
import { TransferReceiptComponent } from '../../components/transfer-receipt/transfer-receipt.component';
import { IconComponent } from '../../../../shared/components/icon/icon.component';
import {
  API_ERROR_MESSAGES,
  NO_RESPONSE_MESSAGE,
  UNEXPECTED_ERROR_MESSAGE,
} from '../../transfer-messages';

interface PendingTransfer {
  request: CreateTransferRequest;
  idempotencyKey: string;
}

@Component({
  selector: 'app-transfer-page',
  imports: [IconComponent, TransferFormComponent, TransferHistoryComponent, TransferReceiptComponent],
  templateUrl: './transfer-page.component.html',
  styleUrl: './transfer-page.component.scss',
})
export class TransferPageComponent implements OnInit {
  private readonly transferService = inject(TransferService);
  private readonly transferForm = viewChild.required(TransferFormComponent);

  readonly accounts = inject(SessionService).session.accounts;
  readonly selectedSource = signal(this.accounts[0].number);
  readonly processing = signal(false);
  readonly receipt = signal<TransferReceipt | null>(null);
  readonly errorMessage = signal<string | null>(null);
  readonly serverFieldErrors = signal<string[]>([]);

  readonly history = signal<TransferHistoryItem[]>([]);
  readonly nextCursor = signal<string | null>(null);
  readonly loadingHistory = signal(false);

  private pendingTransfer: PendingTransfer | null = null;

  ngOnInit(): void {
    this.loadHistory();
  }

  changeSource(accountNumber: string): void {
    this.selectedSource.set(accountNumber);
    this.loadHistory();
  }

  confirmTransfer(request: CreateTransferRequest): void {
    const idempotencyKey = this.idempotencyKeyFor(request);
    this.processing.set(true);
    this.receipt.set(null);
    this.errorMessage.set(null);
    this.serverFieldErrors.set([]);

    this.transferService
      .create(request, idempotencyKey)
      .pipe(finalize(() => this.processing.set(false)))
      .subscribe({
        next: (receipt) => {
          this.pendingTransfer = null;
          this.receipt.set(receipt);
          this.transferForm().clearTransferData();
          this.loadHistory();
        },
        error: (error: unknown) => this.showError(error),
      });
  }

  loadMoreHistory(): void {
    this.loadHistory(this.nextCursor());
  }

  private idempotencyKeyFor(request: CreateTransferRequest): string {
    const isSameIntention =
      this.pendingTransfer !== null &&
      JSON.stringify(this.pendingTransfer.request) === JSON.stringify(request);
    if (!isSameIntention) {
      this.pendingTransfer = { request, idempotencyKey: crypto.randomUUID() };
    }
    return this.pendingTransfer!.idempotencyKey;
  }

  private showError(error: unknown): void {
    if (isRetryable(error)) {
      this.errorMessage.set(NO_RESPONSE_MESSAGE);
      return;
    }
    this.pendingTransfer = null;
    const apiError = error instanceof HttpErrorResponse ? (error.error as ApiError | null) : null;
    this.errorMessage.set(API_ERROR_MESSAGES[apiError?.code ?? ''] ?? UNEXPECTED_ERROR_MESSAGE);
    this.serverFieldErrors.set(apiError?.fields?.map((field) => field.field) ?? []);
    if (apiError?.code !== 'DATOS_INVALIDOS') {
      this.loadHistory();
    }
  }

  private loadHistory(cursor: string | null = null): void {
    this.loadingHistory.set(true);
    this.transferService
      .getHistory(this.selectedSource(), cursor)
      .pipe(finalize(() => this.loadingHistory.set(false)))
      .subscribe({
        next: (page) => {
          this.history.set(cursor ? [...this.history(), ...page.items] : page.items);
          this.nextCursor.set(page.nextCursor);
        },
        error: () => this.errorMessage.set('No fue posible cargar las transferencias de la cuenta.'),
      });
  }
}
