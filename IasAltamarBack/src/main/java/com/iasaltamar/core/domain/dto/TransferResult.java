package com.iasaltamar.core.domain.dto;

import com.iasaltamar.core.domain.model.Transfer;

public record TransferResult(Transfer transfer, boolean replayed) {

    public static TransferResult processed(Transfer transfer) {
        return new TransferResult(transfer, false);
    }

    public static TransferResult replayed(Transfer transfer) {
        return new TransferResult(transfer, true);
    }

    public TransferResult withMaskedDestination() {
        return new TransferResult(transfer.maskDestination(), replayed);
    }
}
