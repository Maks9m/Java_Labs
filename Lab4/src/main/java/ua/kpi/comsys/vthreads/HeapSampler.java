package ua.kpi.comsys.vthreads;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Періодично знімає використання heap і запам'ятовує максимум між викликами {@link #reset()}.
 * Працює на одному фоновому платформному потоці, однаковому для всіх підходів.
 */
public final class HeapSampler implements AutoCloseable {

    private static final long BYTES_IN_MB = 1024 * 1024;

    private final ScheduledExecutorService scheduler;
    private final AtomicLong peakBytes = new AtomicLong();

    public HeapSampler(Duration interval) {
        this.scheduler = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().name("heap-sampler").daemon().factory());
        scheduler.scheduleAtFixedRate(this::sample, 0, interval.toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Використана пам'ять за формулою з умови: (totalMemory - freeMemory) / (1024 * 1024). */
    public static long usedHeapMb() {
        return usedHeapBytes() / BYTES_IN_MB;
    }

    public void reset() {
        peakBytes.set(usedHeapBytes());
    }

    public long peakMb() {
        sample();
        return peakBytes.get() / BYTES_IN_MB;
    }

    private void sample() {
        peakBytes.accumulateAndGet(usedHeapBytes(), Math::max);
    }

    private static long usedHeapBytes() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    @Override
    public void close() {
        scheduler.shutdownNow();
    }
}
