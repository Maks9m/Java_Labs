package ua.kpi.comsys.vthreads;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

/**
 * Параметри бенчмарку. Значення за замовчуванням відповідають умові лабораторної:
 * 1 000 запитів розігріву, 10 000 запитів заміру, затримка агентств 300–700 мс,
 * пул класичної моделі на 10 потоків.
 */
public record BenchmarkConfig(
        int warmupRequests,
        int measuredRequests,
        LatencyProfile latency,
        double failureRate,
        int threadPoolSize,
        int completableFuturePoolSize,
        List<Approach> approaches,
        long seed
) {

    public static final String USAGE = """
            Usage: ./gradlew run --args="[options]"
              --quick                 1000 requests, 100 warm-up, latency 30-70 ms, timeout 100 ms (~20 s)
              --requests=N            measured requests (default 10000)
              --warmup=N              warm-up requests (default 1000)
              --min-delay-ms=N        min agency latency (default 300)
              --max-delay-ms=N        max agency latency (default 700)
              --timeout-ms=N          agency read timeout (default 1000)
              --failure-rate=P        probability of an agency I/O failure, 0..1 (default 0)
              --pool-size=N           ThreadPoolExecutor size (default 10)
              --cf-pool-size=N        CompletableFuture executor size (default 200)
              --approaches=tp,cf,vt   which approaches to run and in which order (default all)
              --seed=N                seed for generated requests (default 42)
              --help                  show this message
            """;

    public BenchmarkConfig {
        if (warmupRequests < 0) {
            throw new IllegalArgumentException("warmup must be >= 0");
        }
        if (measuredRequests < 1) {
            throw new IllegalArgumentException("requests must be >= 1");
        }
        if (approaches.isEmpty()) {
            throw new IllegalArgumentException("At least one approach is required");
        }
        approaches = List.copyOf(approaches);
    }

    public static BenchmarkConfig defaults() {
        return new BenchmarkConfig(1_000, 10_000, LatencyProfile.SPEC, 0.0,
                ThreadPoolScoringEngine.DEFAULT_POOL_SIZE, CompletableFutureScoringEngine.DEFAULT_POOL_SIZE,
                List.of(Approach.values()), 42L);
    }

    /**
     * Розбирає аргументи командного рядка {@code --key=value}. {@code --quick} застосовується
     * першим, тож інші аргументи можуть його уточнити.
     *
     * @throws IllegalArgumentException для невідомого або некоректного аргументу
     */
    public static BenchmarkConfig parse(String... args) {
        boolean quick = Arrays.asList(args).contains("--quick");
        int warmup = quick ? 100 : 1_000;
        int requests = quick ? 1_000 : 10_000;
        long minDelay = quick ? 30 : LatencyProfile.SPEC.min().toMillis();
        long maxDelay = quick ? 70 : LatencyProfile.SPEC.max().toMillis();
        long timeout = quick ? 100 : LatencyProfile.SPEC.readTimeout().toMillis();
        double failureRate = 0.0;
        int poolSize = ThreadPoolScoringEngine.DEFAULT_POOL_SIZE;
        int cfPoolSize = CompletableFutureScoringEngine.DEFAULT_POOL_SIZE;
        List<Approach> approaches = List.of(Approach.values());
        long seed = 42L;

        for (String arg : args) {
            if (arg.equals("--quick")) {
                continue;
            }
            String[] parts = arg.split("=", 2);
            if (parts.length != 2 || !parts[0].startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument: " + arg);
            }
            String value = parts[1];
            try {
                switch (parts[0]) {
                    case "--requests" -> requests = Integer.parseInt(value);
                    case "--warmup" -> warmup = Integer.parseInt(value);
                    case "--min-delay-ms" -> minDelay = Long.parseLong(value);
                    case "--max-delay-ms" -> maxDelay = Long.parseLong(value);
                    case "--timeout-ms" -> timeout = Long.parseLong(value);
                    case "--failure-rate" -> failureRate = Double.parseDouble(value);
                    case "--pool-size" -> poolSize = Integer.parseInt(value);
                    case "--cf-pool-size" -> cfPoolSize = Integer.parseInt(value);
                    case "--approaches" -> approaches = Arrays.stream(value.split(",")).map(Approach::fromCode).toList();
                    case "--seed" -> seed = Long.parseLong(value);
                    default -> throw new IllegalArgumentException("Unknown option: " + parts[0]);
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid number in " + arg, e);
            }
        }
        if (!(failureRate >= 0.0 && failureRate <= 1.0)) {
            throw new IllegalArgumentException("failure-rate must be in [0, 1]");
        }
        LatencyProfile latency = new LatencyProfile(
                Duration.ofMillis(minDelay), Duration.ofMillis(maxDelay), Duration.ofMillis(timeout));
        return new BenchmarkConfig(warmup, requests, latency, failureRate, poolSize, cfPoolSize, approaches, seed);
    }
}
