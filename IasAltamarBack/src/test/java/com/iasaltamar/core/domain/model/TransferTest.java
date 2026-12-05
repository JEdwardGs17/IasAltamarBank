package com.iasaltamar.core.domain.model;

import com.iasaltamar.core.domain.errors.BusinessRuleException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransferTest {

    private static final Instant NOW = Instant.parse("2026-12-03T15:04:05Z");

    private Transfer request(String source, String destination, long amount) {
        return Transfer.builder()
                .clientId("C-1001")
                .idempotencyKey(UUID.randomUUID())
                .sourceAccount(source)
                .destinationAccount(destination)
                .amount(amount)
                .description("Arriendo diciembre")
                .build();
    }

    @Test
    void sameSourceAndDestinationIsRejected() {
        assertThatThrownBy(() -> request("4570018821", "4570018821", 1_000).validateDifferentAccounts())
                .isInstanceOf(BusinessRuleException.class)
                .extracting("reason").isEqualTo(RejectionReason.SAME_ACCOUNT);
    }

    @Test
    void dailyLimitAllowsUpToFiveMillion() {
        Transfer transfer = request("4570018821", "4570033307", 1_000_000);

        assertThatCode(() -> transfer.validateDailyLimit(4_000_000)).doesNotThrowAnyException();
        assertThatThrownBy(() -> transfer.validateDailyLimit(4_000_001))
                .isInstanceOf(BusinessRuleException.class)
                .extracting("reason").isEqualTo(RejectionReason.DAILY_LIMIT_EXCEEDED);
    }

    @Test
    void sameRequestMeansSameAccountsAmountAndDescription() {
        Transfer original = request("4570018821", "4570033307", 250_000);

        assertThat(original.isSameRequestAs(request("4570018821", "4570033307", 250_000))).isTrue();
        assertThat(original.isSameRequestAs(request("4570018821", "4570033307", 260_000))).isFalse();
        assertThat(original.isSameRequestAs(request("4570018821", "4570026134", 250_000))).isFalse();
    }

    @Test
    void applyAndRejectSetStatusAndDate() {
        Transfer transfer = request("4570018821", "4570033307", 250_000);

        assertThat(transfer.apply(NOW).getStatus()).isEqualTo(TransferStatus.APPLIED);
        assertThat(transfer.apply(NOW).getCreatedAt()).isEqualTo(NOW);
        assertThat(transfer.reject(RejectionReason.INSUFFICIENT_BALANCE, NOW).getRejectionReason())
                .isEqualTo(RejectionReason.INSUFFICIENT_BALANCE);
    }

    @Test
    void maskDestinationKeepsOnlyTheLastFourDigits() {
        Transfer transfer = request("4570018821", "4570033307", 250_000);

        assertThat(transfer.maskDestination().getDestinationAccount()).isEqualTo("XXXXXX3307");
        assertThat(transfer.maskDestination().getSourceAccount()).isEqualTo("4570018821");
    }
}
