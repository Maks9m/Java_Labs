package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Модель 2: асинхронні ланцюжки {@link CompletableFuture} на окремому обмеженому пулі
 * платформних потоків.
 *
 * <p>Виклики агентств стартують через {@code supplyAsync} і поєднуються через {@code allOf}.
 * Ланцюжок не блокує потік клієнта, але самі агентства блокуючі, тож кожен виклик
 * усе одно займає потік ОС із пулу.
 */
public final class CompletableFutureScoringEngine extends AbstractScoringEngine {

    public static final int DEFAULT_POOL_SIZE = 200;
    public static final String THREAD_PREFIX = "cf-scoring-";

    private final ExecutorService executor;
    private final int poolSize;

    public CompletableFutureScoringEngine(List<CreditAgency> agencies) {
        this(agencies, DEFAULT_POOL_SIZE, RetryPolicy.DEFAULT);
    }

    public CompletableFutureScoringEngine(List<CreditAgency> agencies, int poolSize, RetryPolicy retryPolicy) {
        super(agencies, retryPolicy);
        if (poolSize < 1) {
            throw new IllegalArgumentException("poolSize must be >= 1, got " + poolSize);
        }
        this.poolSize = poolSize;
        this.executor = Executors.newFixedThreadPool(poolSize, Thread.ofPlatform().name(THREAD_PREFIX, 0).factory());
    }

    @Override
    public String name() {
        return "CompletableFuture(" + poolSize + ")";
    }

    /**
     * Неблокуючий варіант {@link #evaluateRequest}. Валідація виконується одразу
     * (кидає {@link IllegalArgumentException}), збої агентств завершують future
     * з {@link ScoringServiceException}.
     */
    public CompletableFuture<ScoringVerdict> evaluateRequestAsync(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long start = System.nanoTime();
        return scoresAsync(request).thenApply(scores -> ScoringRules.verdict(request, scores, start));
    }

    @Override
    protected List<RiskScore> collectScores(CreditRequest request) {
        CompletableFuture<List<RiskScore>> scores = scoresAsync(request);
        try {
            return scores.get();
        } catch (ExecutionException e) {
            throw unwrap(e.getCause());
        } catch (InterruptedException e) {
            scores.cancel(true);
            Thread.currentThread().interrupt();
            throw new ScoringServiceException("Scoring of request was interrupted", e);
        }
    }

    private CompletableFuture<List<RiskScore>> scoresAsync(CreditRequest request) {
        List<CompletableFuture<RiskScore>> calls;
        try {
            calls = agencies.stream()
                    .map(agency -> CompletableFuture.supplyAsync(() -> callAgency(agency, request), executor))
                    .toList();
        } catch (RejectedExecutionException e) {
            throw new IllegalStateException(name() + " engine is closed", e);
        }

        CompletableFuture<Void> all = CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new));
        // allOf чекає на всі виклики навіть після збою одного; завершуємо його одразу при першій помилці.
        calls.forEach(call -> call.whenComplete((score, failure) -> {
            if (failure != null) {
                all.completeExceptionally(failure);
            }
        }));
        return all.thenApply(ignored -> calls.stream().map(CompletableFuture::join).toList());
    }

    private RiskScore callAgency(CreditAgency agency, CreditRequest request) {
        try {
            return client.call(agency, request);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScoringServiceException(agency.name() + " call was interrupted", e);
        }
    }

    @Override
    public void close() {
        shutdownGracefully(executor);
    }
}
