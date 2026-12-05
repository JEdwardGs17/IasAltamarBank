package com.iasaltamar.adapters.entrypoint.http.transfer;

import com.iasaltamar.adapters.entrypoint.http.ErrorResponse;
import com.iasaltamar.core.domain.constants.PaginationConstants;
import com.iasaltamar.core.domain.dto.TransferResult;
import com.iasaltamar.core.domain.model.Transfer;
import com.iasaltamar.core.ports.input.TransferUseCase;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

            @RequestParam("cuentaOrigen")
            @Pattern(regexp = "\\d{10}", message = "Must have 10 digits")
            String sourceAccount,

            @RequestParam(value = "cursor", required = false)
            @Pattern(regexp = "T-\\d{4,18}", message = "Is not a valid cursor")
            String cursor,

            @RequestParam(value = "limite", required = false)
            @Min(value = 1, message = "Must be at least 1")
            @Max(value = PaginationConstants.MAX_PAGE_SIZE, message = "Must be at most 100")
            Integer limit) {
        return transferUseCase.getTransfers(
                        clientId,
                        sourceAccount,
                        TransferDTO.parseId(cursor),
                        limit == null ? PaginationConstants.DEFAULT_PAGE_SIZE : limit)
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
