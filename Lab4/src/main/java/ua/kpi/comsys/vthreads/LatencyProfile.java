package ua.kpi.comsys.vthreads;

import java.time.Duration;
import java.util.Objects;

public record LatencyProfile(Duration min, Duration max, Duration readTimeout) {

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
