package com.iasaltamar.core.ports.input;

import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.model.Transfer;
import reactor.core.publisher.Mono;

public interface TransferUseCase {

    Mono<TransferResult> processTransfer(Transfer request);
}
