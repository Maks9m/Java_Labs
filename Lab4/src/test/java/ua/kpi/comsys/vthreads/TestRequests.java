package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.time.Duration;

final class TestRequests {

    static final RetryPolicy NO_BACKOFF = new RetryPolicy(2, Duration.ZERO);

    private TestRequests() {
    }

    static CreditRequest valid() {
        return new CreditRequest("1234567890", new BigDecimal("50000.00"), 24);
    }
}
