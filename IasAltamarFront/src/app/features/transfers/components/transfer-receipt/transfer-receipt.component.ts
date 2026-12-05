import { Component, ElementRef, afterNextRender, input, viewChild } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { TransferReceipt } from '../../../../core/models/transfer.model';
import { MaskedAccountPipe } from '../../../../shared/pipes/masked-account.pipe';

@Component({
  selector: 'app-transfer-receipt',
  imports: [CurrencyPipe, DatePipe, MaskedAccountPipe],
  templateUrl: './transfer-receipt.component.html',
})
export class TransferReceiptComponent {
  readonly receipt = input.required<TransferReceipt>();

  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');

  constructor() {
    afterNextRender(() => this.heading().nativeElement.focus());
  }
}
