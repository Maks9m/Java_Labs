package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class BenchmarkSupportTest {

    @Test
    void defaultConfigMatchesSpecification() {
        BenchmarkConfig config = BenchmarkConfig.parse();
        assertEquals(1_000, config.warmupRequests());
        assertEquals(10_000, config.measuredRequests());
        assertEquals(Duration.ofMillis(300), config.latency().min());
        assertEquals(Duration.ofMillis(700), config.latency().max());
        assertEquals(10, config.threadPoolSize());
        assertEquals(List.of(Approach.values()), config.approaches());
    }

    @Test
    void quickModeCanBeOverridden() {
        BenchmarkConfig config = BenchmarkConfig.parse("--quick", "--requests=500", "--approaches=vt,tp");
        assertEquals(100, config.warmupRequests());
        assertEquals(500, config.measuredRequests());
        assertEquals(Duration.ofMillis(70), config.latency().max());
        assertEquals(List.of(Approach.VIRTUAL_THREADS, Approach.THREAD_POOL), config.approaches());
    }

    @Test
    void rejectsUnknownOrInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--unknown=1"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--requests=abc"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--approaches=xx"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("--failure-rate=2"));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkConfig.parse("requests=10"));
    }

    @Test
    void generatedRequestsAreValid() {
        new CreditRequestGenerator(1).generate(1_000)
                .forEach(request -> assertDoesNotThrow(() -> CreditRequestValidator.validate(request)));
    }

    @Test
    void percentilesUseNearestRank() {
        long[] latencies = new long[100];
        for (int i = 0; i < latencies.length; i++) {
            latencies[i] = (i + 1) * 1_000_000L;
        }
        LoadRunner.PhaseResult result = new LoadRunner.PhaseResult(100, latencies, 0, 0, 1_000_000_000L);
        assertEquals(50.0, result.percentileMs(50));
        assertEquals(95.0, result.percentileMs(95));
        assertEquals(99.0, result.percentileMs(99));
        assertEquals(100.0, result.throughput());
    }
}
