package com.iasaltamar.core.ports.input;

import com.iasaltamar.core.domain.dto.TransferPage;
import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.model.Transfer;
import reactor.core.publisher.Mono;

public interface TransferUseCase {

    Mono<TransferResult> processTransfer(Transfer request);

    Mono<TransferPage> getTransfers(String clientId, String sourceAccount, Long cursor, int limit);
}
