package ua.kpi.comsys.vthreads;

import java.time.Duration;
import java.util.Objects;

/**
 * Параметри імітованої мережевої затримки агентства.
 *
 * @param min         мінімальна затримка відповіді
 * @param max         максимальна затримка відповіді
 * @param readTimeout тайм-аут читання: довша відповідь завершується {@link java.net.SocketTimeoutException}
 */
public record LatencyProfile(Duration min, Duration max, Duration readTimeout) {

    /** Затримка 300–700 мс зі специфікації та тайм-аут 1 с. */
    public static final LatencyProfile SPEC = new LatencyProfile(
            Duration.ofMillis(300), Duration.ofMillis(700), Duration.ofSeconds(1));

    public LatencyProfile {
        Objects.requireNonNull(min, "min");
        Objects.requireNonNull(max, "max");
        Objects.requireNonNull(readTimeout, "readTimeout");
        if (min.isNegative() || min.compareTo(max) > 0) {
            throw new IllegalArgumentException("Expected 0 <= min <= max, got min=%s, max=%s".formatted(min, max));
        }
        if (!readTimeout.isPositive()) {
            throw new IllegalArgumentException("readTimeout must be positive, got " + readTimeout);
        }
    }
}
