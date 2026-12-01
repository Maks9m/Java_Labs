package ua.kpi.comsys.vthreads;

import java.time.Duration;
import java.util.Objects;

/**
 * Політика повторних спроб виклику агентства.
 *
 * @param maxAttempts загальна кількість спроб (1 означає без повторів)
 * @param backoff     пауза між спробами
 */
public record RetryPolicy(int maxAttempts, Duration backoff) {

    /** Одна повторна спроба з паузою 50 мс. */
    public static final RetryPolicy DEFAULT = new RetryPolicy(2, Duration.ofMillis(50));

    public RetryPolicy {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1, got " + maxAttempts);
        }
        Objects.requireNonNull(backoff, "backoff");
        if (backoff.isNegative()) {
            throw new IllegalArgumentException("backoff must not be negative, got " + backoff);
        }
    }
}
