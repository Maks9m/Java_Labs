package ua.kpi.comsys.vthreads;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Генератор навантаження: усі заявки подаються одночасно, кожна у власному віртуальному
 * потоці-клієнті, що блокується на {@link FinancialScoringEngine#evaluateRequest}.
 *
 * <p>Клієнти однакові для всіх трьох підходів, тож різниця в метриках походить
 * від моделі виконання всередині сервісу. Латентність — це повний час від подання
 * заявки до отримання вердикту, включно з очікуванням у черзі пулу.
 */
public final class LoadRunner {

    private LoadRunner() {
    }

    public static PhaseResult run(FinancialScoringEngine engine, List<CreditRequest> requests) {
        long[] latencyNanos = new long[requests.size()];
        AtomicInteger approved = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        long start = System.nanoTime();
        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < requests.size(); i++) {
                int index = i;
                clients.submit(() -> {
                    long requestStart = System.nanoTime();
                    try {
                        if (engine.evaluateRequest(requests.get(index)).approved()) {
                            approved.incrementAndGet();
                        }
                        latencyNanos[index] = System.nanoTime() - requestStart;
                    } catch (RuntimeException e) {
                        latencyNanos[index] = -1;
                        failed.incrementAndGet();
                    }
                });
            }
        }
        long elapsedNanos = System.nanoTime() - start;

        long[] succeeded = Arrays.stream(latencyNanos).filter(nanos -> nanos >= 0).sorted().toArray();
        return new PhaseResult(requests.size(), succeeded, approved.get(), failed.get(), elapsedNanos);
    }

    /**
     * @param sortedLatencyNanos латентності успішних заявок, відсортовані за зростанням
     */
    public record PhaseResult(int requests, long[] sortedLatencyNanos, int approved, int failed, long elapsedNanos) {

        public double elapsedMs() {
            return elapsedNanos / 1_000_000.0;
        }

        /** Пропускна здатність за всіма завершеними заявками (ops/sec). */
        public double throughput() {
            return requests / (elapsedNanos / 1_000_000_000.0);
        }

        /** Перцентиль методом найближчого рангу, у мілісекундах. */
        public double percentileMs(double percentile) {
            if (sortedLatencyNanos.length == 0) {
                return Double.NaN;
            }
            int rank = (int) Math.ceil(percentile / 100.0 * sortedLatencyNanos.length);
            int index = Math.clamp(rank - 1, 0, sortedLatencyNanos.length - 1);
            return sortedLatencyNanos[index] / 1_000_000.0;
        }
    }
}
