import { Component, input, output } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { TransferHistoryItem } from '../../../../core/models/transfer.model';
import { IconComponent } from '../../../../shared/components/icon/icon.component';
import { MaskedAccountPipe } from '../../../../shared/pipes/masked-account.pipe';
import { API_ERROR_MESSAGES, STATUS_LABELS } from '../../transfer-messages';

@Component({
  selector: 'app-transfer-history',
  imports: [CurrencyPipe, DatePipe, IconComponent, MaskedAccountPipe],
  templateUrl: './transfer-history.component.html',
  styleUrl: './transfer-history.component.scss',
})
export class TransferHistoryComponent {
  readonly sourceAccount = input.required<string>();
  readonly transfers = input.required<TransferHistoryItem[]>();
  readonly hasMore = input(false);
  readonly loading = input(false);
  readonly loadMore = output<void>();

  protected readonly statusLabels = STATUS_LABELS;
  protected readonly reasonLabels = API_ERROR_MESSAGES;
}
