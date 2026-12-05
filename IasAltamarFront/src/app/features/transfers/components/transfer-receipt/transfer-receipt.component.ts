import { Component, ElementRef, afterNextRender, input, viewChild } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { TransferReceipt } from '../../../../core/models/transfer.model';
import { IconComponent } from '../../../../shared/components/icon/icon.component';
import { MaskedAccountPipe } from '../../../../shared/pipes/masked-account.pipe';

@Component({
  selector: 'app-transfer-receipt',
  imports: [CurrencyPipe, DatePipe, IconComponent, MaskedAccountPipe],
  templateUrl: './transfer-receipt.component.html',
  styleUrl: './transfer-receipt.component.scss',
})
export class TransferReceiptComponent {
  readonly receipt = input.required<TransferReceipt>();

  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');

  constructor() {
    afterNextRender(() => this.heading().nativeElement.focus());
  }
}
