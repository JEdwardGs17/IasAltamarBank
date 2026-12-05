export type TransferStatus = 'APLICADA' | 'RECHAZADA';

export interface CreateTransferRequest {
  sourceAccount: string;
  destinationAccount: string;
  amount: number;
  description: string | null;
}

export interface TransferReceipt {
  id: string;
  status: TransferStatus;
  sourceAccount: string;
  destinationAccount: string;
  amount: number;
  createdAt: string;
}

export interface TransferHistoryItem extends TransferReceipt {
  rejectionReason: string | null;
  description: string | null;
}

export interface TransferHistoryPage {
  items: TransferHistoryItem[];
  nextCursor: string | null;
}
