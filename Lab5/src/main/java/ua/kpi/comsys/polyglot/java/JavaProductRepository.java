package ua.kpi.comsys.polyglot.java;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ThreadLocalRandom;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public class JavaProductRepository {
    public static final Duration MIN_LATENCY = Duration.ofMillis(150);
    public static final Duration MAX_LATENCY = Duration.ofMillis(250);

    private static final Map<Long, BigDecimal> DEFAULT_CATALOG = Map.of(
            101L, new BigDecimal("1299.99"),
            102L, new BigDecimal("849.50"),
            103L, new BigDecimal("199.00"),
            104L, new BigDecimal("49.90"),
            105L, new BigDecimal("2499.00")
    );

    private final Map<Long, BigDecimal> basePrices;
    private final long minLatencyMs;
    private final long maxLatencyMs;

    public JavaProductRepository() {
        this(DEFAULT_CATALOG, MIN_LATENCY, MAX_LATENCY);
    }

    public JavaProductRepository(Map<Long, BigDecimal> basePrices, Duration minLatency, Duration maxLatency) {
        Objects.requireNonNull(basePrices, "Base prices required");
        Objects.requireNonNull(minLatency, "Min latency required");
        Objects.requireNonNull(maxLatency, "Max latency required");
        if (minLatency.isNegative() || minLatency.compareTo(maxLatency) > 0) {
            throw new IllegalArgumentException(
                    "Latency range must satisfy 0 <= min <= max, got [" + minLatency + ", " + maxLatency + "]");
        }
        this.basePrices = Map.copyOf(basePrices);
        this.minLatencyMs = minLatency.toMillis();
        this.maxLatencyMs = maxLatency.toMillis();
    }

    /**
     * Blocks for the simulated I/O latency, then returns the base price.
     *
     * @return the price, or {@code null} if the product is not in the catalog
     * @throws CancellationException if the calling thread is interrupted while waiting
     */
    public @Nullable BigDecimal findBasePrice(long productId) {
        simulateIoDelay();
        return basePrices.get(productId);
    }

    public @NonNull String getStoreLocation() {
        return "KPI-COMSYS-MAIN";
    }

    private void simulateIoDelay() {
        long delayMs = ThreadLocalRandom.current().nextLong(minLatencyMs, maxLatencyMs + 1);
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            // Kotlin's runInterruptible treats this as cooperative cancellation rather than a failure.
            var cancellation = new CancellationException("Price lookup interrupted");
            cancellation.initCause(e);
            throw cancellation;
        }
    }
}
