package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Модель 1: класичний {@link ThreadPoolExecutor} з фіксованою кількістю платформних потоків ОС.
 *
 * <p>Кожен виклик агентства займає потік пулу на весь час блокуючого I/O, тож пропускна
 * здатність обмежена розміром пулу: зайві задачі чекають у черзі.
 */
public final class ThreadPoolScoringEngine extends AbstractScoringEngine {

    public static final int DEFAULT_POOL_SIZE = 10;
    public static final String THREAD_PREFIX = "tp-scoring-";

    private final ThreadPoolExecutor executor;

    public ThreadPoolScoringEngine(List<CreditAgency> agencies) {
        this(agencies, DEFAULT_POOL_SIZE, RetryPolicy.DEFAULT);
    }

    public ThreadPoolScoringEngine(List<CreditAgency> agencies, int poolSize, RetryPolicy retryPolicy) {
        super(agencies, retryPolicy);
        if (poolSize < 1) {
            throw new IllegalArgumentException("poolSize must be >= 1, got " + poolSize);
        }
        this.executor = new ThreadPoolExecutor(
                poolSize, poolSize,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(),
                Thread.ofPlatform().name(THREAD_PREFIX, 0).factory());
    }

    @Override
    public String name() {
        return "ThreadPoolExecutor(" + executor.getCorePoolSize() + ")";
    }

    @Override
    protected List<RiskScore> collectScores(CreditRequest request) {
        return fetchInParallel(executor, request);
    }

    @Override
    public void close() {
        shutdownGracefully(executor);
    }
}
