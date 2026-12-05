package com.iasaltamar.core.domain.constants;

import java.time.ZoneOffset;

public final class TransferConstants {

    public static final long MIN_AMOUNT = 1_000;
    public static final long MAX_AMOUNT = 3_000_000;
    public static final long DAILY_LIMIT = 5_000_000;
    public static final ZoneOffset COLOMBIA_OFFSET = ZoneOffset.ofHours(-5);

    private TransferConstants() {
    }
}
