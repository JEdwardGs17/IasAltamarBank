package com.iasaltamar.core.domain.dto;

import com.iasaltamar.core.domain.model.Transfer;

import java.util.List;

public record TransferPage(List<Transfer> items, Long nextCursor) {

    public static TransferPage of(List<Transfer> fetched, int limit) {
        if (fetched.size() <= limit) {
            return new TransferPage(fetched, null);
        }
        List<Transfer> items = fetched.subList(0, limit);
        return new TransferPage(items, items.get(limit - 1).getId());
    }
}
