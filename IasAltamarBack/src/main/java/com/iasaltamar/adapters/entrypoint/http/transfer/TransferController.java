package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.iasaltamar.adapters.entrypoint.http.ErrorResponse;
import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.ports.input.TransferUseCase;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/v1/transferencias")
@RequiredArgsConstructor
public class TransferController {

    private final TransferUseCase transferUseCase;

    @PostMapping
    public Mono<ResponseEntity<?>> processTransfer(
            @RequestHeader("X-Cliente-Id") String clientId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody TransferDTO.Request request) {
        return transferUseCase.processTransfer(request.toDomain(clientId, idempotencyKey))
                .map(TransferController::toResponse);
    }

    @GetMapping
    public Mono<TransferDTO.Page> getTransfers(
            @RequestHeader("X-Cliente-Id") String clientId,
            @Valid TransferDTO.Query query) {
        return transferUseCase.getTransfers(clientId, query.sourceAccount(), query.cursorId(), query.pageSize())
                .map(TransferDTO.Page::fromDomain);
    }

    private static ResponseEntity<?> toResponse(TransferResult result) {
        Transfer transfer = result.transfer();
        if (!transfer.isApplied()) {
            return ResponseEntity.unprocessableEntity().body(ErrorResponse.rejected(transfer.getRejectionReason()));
        }
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(TransferDTO.Response.fromDomain(transfer));
    }
}
