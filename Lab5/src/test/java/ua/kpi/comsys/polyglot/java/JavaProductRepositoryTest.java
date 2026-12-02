package ua.kpi.comsys.polyglot.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class JavaProductRepositoryTest {

    @Test
    void returnsPriceForKnownProduct() {
        var repo = new JavaProductRepository(Map.of(7L, new BigDecimal("12.50")), Duration.ZERO, Duration.ZERO);

        assertEquals(new BigDecimal("12.50"), repo.findBasePrice(7L));
    }

    @Test
    void returnsNullForUnknownProduct() {
        var repo = new JavaProductRepository(Map.of(7L, BigDecimal.ONE), Duration.ZERO, Duration.ZERO);

        assertNull(repo.findBasePrice(8L));
    }

    @Test
    void defaultRepositoryKnowsCatalogAndSimulatesLatency() {
        var repo = new JavaProductRepository();

        long start = System.nanoTime();
        var price = repo.findBasePrice(101L);
        long elapsedMs = Duration.ofNanos(System.nanoTime() - start).toMillis();

        assertEquals(new BigDecimal("1299.99"), price);
        assertTrue(elapsedMs >= JavaProductRepository.MIN_LATENCY.toMillis(), "elapsed " + elapsedMs + " ms");
    }

    @Test
    void exposesStoreLocation() {
        assertEquals("KPI-COMSYS-MAIN", new JavaProductRepository().getStoreLocation());
    }

    @Test
    void rejectsInvalidLatencyRange() {
        assertThrows(IllegalArgumentException.class,
                () -> new JavaProductRepository(Map.of(), Duration.ofMillis(10), Duration.ofMillis(5)));
        assertThrows(IllegalArgumentException.class,
                () -> new JavaProductRepository(Map.of(), Duration.ofMillis(-1), Duration.ofMillis(5)));
    }

    @Test
    void interruptionDuringLookupBecomesCancellation() throws InterruptedException {
        var repo = new JavaProductRepository(Map.of(1L, BigDecimal.ONE), Duration.ofSeconds(10), Duration.ofSeconds(10));
        var failure = new AtomicReference<Throwable>();

        var lookup = Thread.ofVirtual().start(() -> {
            try {
                repo.findBasePrice(1L);
            } catch (Throwable t) {
                failure.set(t);
            }
        });
        lookup.interrupt();
        lookup.join(Duration.ofSeconds(5));

        assertInstanceOf(CancellationException.class, failure.get());
        assertInstanceOf(InterruptedException.class, failure.get().getCause());
    }
}
