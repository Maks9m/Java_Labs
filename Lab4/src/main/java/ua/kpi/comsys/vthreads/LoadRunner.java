package ua.kpi.comsys.vthreads;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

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

    public record PhaseResult(int requests, long[] sortedLatencyNanos, int approved, int failed, long elapsedNanos) {

        public double elapsedMs() {
            return elapsedNanos / 1_000_000.0;
        }

        public double throughput() {
            return requests / (elapsedNanos / 1_000_000_000.0);
        }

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
