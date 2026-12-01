package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Навантажувальний бенчмарк трьох моделей виконання сервісу скорингу.
 *
 * <p>Для кожного підходу: розігрів (1 000 заявок) → замір (10 000 одночасних заявок) →
 * фіксація throughput, p50/p95/p99, піку платформних потоків ОС та використання heap.
 * Підходи виконуються послідовно в одній JVM; перед кожним заміром викликається GC
 * і скидається лічильник піку потоків.
 */
public final class PerformanceBenchmarkMain {

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private PerformanceBenchmarkMain() {
    }

    public static void main(String[] args) {
        if (List.of(args).contains("--help")) {
            System.out.print(BenchmarkConfig.USAGE);
            return;
        }
        BenchmarkConfig config;
        try {
            config = BenchmarkConfig.parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.err.print(BenchmarkConfig.USAGE);
            System.exit(2);
            return;
        }

        printConfig(config);
        List<CreditAgency> agencies = CreditAgencies.simulated(config.latency(), config.failureRate());
        CreditRequestGenerator generator = new CreditRequestGenerator(config.seed());
        List<CreditRequest> warmupRequests = generator.generate(config.warmupRequests());
        List<CreditRequest> measuredRequests = generator.generate(config.measuredRequests());

        List<BenchmarkResult> results = new ArrayList<>();
        try (HeapSampler heap = new HeapSampler(Duration.ofMillis(10))) {
            for (Approach approach : config.approaches()) {
                results.add(runApproach(approach, config, agencies, warmupRequests, measuredRequests, heap));
            }
        }
        printSummary(results);
    }

    private static BenchmarkResult runApproach(Approach approach, BenchmarkConfig config, List<CreditAgency> agencies,
                                               List<CreditRequest> warmupRequests, List<CreditRequest> measuredRequests,
                                               HeapSampler heap) {
        try (AbstractScoringEngine engine = approach.createEngine(config, agencies)) {
            System.out.printf("%n=== %s ===%n", engine.name());

            System.out.printf("Warm-up phase: %d requests...%n", warmupRequests.size());
            LoadRunner.PhaseResult warmup = LoadRunner.run(engine, warmupRequests);
            System.out.printf("  done in %.0f ms (%d failed)%n", warmup.elapsedMs(), warmup.failed());

            System.gc();
            int threadsBefore = THREADS.getThreadCount();
            long startedBefore = THREADS.getTotalStartedThreadCount();
            long heapBeforeMb = HeapSampler.usedHeapMb();
            THREADS.resetPeakThreadCount();
            heap.reset();

            System.out.printf("Execution phase: %d concurrent requests...%n", measuredRequests.size());
            LoadRunner.PhaseResult phase = LoadRunner.run(engine, measuredRequests);

            BenchmarkResult result = new BenchmarkResult(
                    engine.name(), phase,
                    threadsBefore,
                    THREADS.getPeakThreadCount(),
                    THREADS.getTotalStartedThreadCount() - startedBefore,
                    heapBeforeMb,
                    HeapSampler.usedHeapMb(),
                    heap.peakMb());
            result.printDetails();
            return result;
        }
    }

    private static void printConfig(BenchmarkConfig config) {
        System.out.println("Financial scoring benchmark (variant 2)");
        System.out.printf("JDK %s, %d CPUs, max heap %d MB%n", Runtime.version(),
                Runtime.getRuntime().availableProcessors(), Runtime.getRuntime().maxMemory() / (1024 * 1024));
        System.out.printf("Warm-up: %d, measured: %d, agency latency %d-%d ms, timeout %d ms, failure rate %.3f%n",
                config.warmupRequests(), config.measuredRequests(),
                config.latency().min().toMillis(), config.latency().max().toMillis(),
                config.latency().readTimeout().toMillis(), config.failureRate());
    }

    private static void printSummary(List<BenchmarkResult> results) {
        System.out.println();
        System.out.println("=== Summary ===");
        String format = "| %-24s | %10s | %10s | %9s | %8s | %8s | %8s | %12s | %13s | %9s | %9s |%n";
        System.out.printf(format, "Approach", "Total, ms", "ops/sec", "Speedup", "p50, ms", "p95, ms", "p99, ms",
                "Peak threads", "Started thr.", "Heap, MB", "Peak heap");
        System.out.printf(format, "-".repeat(24), "-".repeat(10), "-".repeat(10), "-".repeat(9), "-".repeat(8),
                "-".repeat(8), "-".repeat(8), "-".repeat(12), "-".repeat(13), "-".repeat(9), "-".repeat(9));
        double baselineThroughput = results.getFirst().phase().throughput();
        for (BenchmarkResult r : results) {
            System.out.printf(format, r.approach(),
                    "%.0f".formatted(r.phase().elapsedMs()),
                    "%.1f".formatted(r.phase().throughput()),
                    "x%.1f".formatted(r.phase().throughput() / baselineThroughput),
                    "%.1f".formatted(r.phase().percentileMs(50)),
                    "%.1f".formatted(r.phase().percentileMs(95)),
                    "%.1f".formatted(r.phase().percentileMs(99)),
                    r.peakThreads(), r.startedThreads(), r.heapAfterMb(), r.heapPeakMb());
        }
        System.out.printf("Speedup = throughput relative to %s.%n", results.getFirst().approach());
    }

    /**
     * Метрики одного підходу у фазі заміру.
     *
     * @param threadsBefore  живі платформні потоки перед заміром
     * @param peakThreads    пік платформних потоків ({@link ThreadMXBean#getPeakThreadCount()})
     * @param startedThreads скільки платформних потоків створено під час заміру
     */
    record BenchmarkResult(String approach, LoadRunner.PhaseResult phase, int threadsBefore, int peakThreads,
                           long startedThreads, long heapBeforeMb, long heapAfterMb, long heapPeakMb) {

        void printDetails() {
            System.out.printf("  Total time:        %.0f ms%n", phase.elapsedMs());
            System.out.printf("  Throughput:        %.1f ops/sec%n", phase.throughput());
            System.out.printf("  Latency p50/p95/p99: %.1f / %.1f / %.1f ms%n",
                    phase.percentileMs(50), phase.percentileMs(95), phase.percentileMs(99));
            System.out.printf("  Succeeded/failed:  %d / %d (approved %d)%n",
                    phase.sortedLatencyNanos().length, phase.failed(), phase.approved());
            System.out.printf("  Platform threads:  %d before, peak %d, %d started during the phase%n",
                    threadsBefore, peakThreads, startedThreads);
            System.out.printf("  Heap usage:        %d MB before, %d MB after, %d MB peak%n",
                    heapBeforeMb, heapAfterMb, heapPeakMb);
        }
    }
}
