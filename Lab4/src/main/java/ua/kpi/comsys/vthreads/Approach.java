package ua.kpi.comsys.vthreads;

import java.util.Arrays;
import java.util.List;

/**
 * Три моделі виконання, що порівнюються в бенчмарку.
 */
public enum Approach {

    THREAD_POOL("tp") {
        @Override
        AbstractScoringEngine createEngine(BenchmarkConfig config, List<CreditAgency> agencies) {
            return new ThreadPoolScoringEngine(agencies, config.threadPoolSize(), RetryPolicy.DEFAULT);
        }
    },
    COMPLETABLE_FUTURE("cf") {
        @Override
        AbstractScoringEngine createEngine(BenchmarkConfig config, List<CreditAgency> agencies) {
            return new CompletableFutureScoringEngine(agencies, config.completableFuturePoolSize(), RetryPolicy.DEFAULT);
        }
    },
    VIRTUAL_THREADS("vt") {
        @Override
        AbstractScoringEngine createEngine(BenchmarkConfig config, List<CreditAgency> agencies) {
            return new VirtualThreadScoringEngine(agencies, RetryPolicy.DEFAULT);
        }
    };

    private final String code;

    Approach(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    abstract AbstractScoringEngine createEngine(BenchmarkConfig config, List<CreditAgency> agencies);

    public static Approach fromCode(String code) {
        return Arrays.stream(values())
                .filter(approach -> approach.code.equalsIgnoreCase(code.strip()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown approach '%s', expected one of tp, cf, vt".formatted(code)));
    }
}
