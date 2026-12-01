package ua.kpi.comsys.vthreads;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

public abstract sealed class AbstractScoringEngine implements FinancialScoringEngine, AutoCloseable
        permits ThreadPoolScoringEngine, CompletableFutureScoringEngine, VirtualThreadScoringEngine {

    protected static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(10);

    protected final List<CreditAgency> agencies;
    protected final ResilientAgencyClient client;

    protected AbstractScoringEngine(List<CreditAgency> agencies, RetryPolicy retryPolicy) {
        Objects.requireNonNull(agencies, "agencies");
        if (agencies.isEmpty()) {
            throw new IllegalArgumentException("At least one agency is required");
        }
        this.agencies = List.copyOf(agencies);
        this.client = new ResilientAgencyClient(retryPolicy);
    }

    public abstract String name();

    @Override
    public final ScoringVerdict evaluateRequest(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long start = System.nanoTime();
        List<RiskScore> scores = collectScores(request);
        return ScoringRules.verdict(request, scores, start);
    }

    protected abstract List<RiskScore> collectScores(CreditRequest request);

    @Override
    public abstract void close();

    protected final List<RiskScore> fetchInParallel(ExecutorService executor, CreditRequest request) {
        CompletionService<RiskScore> completion = new ExecutorCompletionService<>(executor);
        List<Future<RiskScore>> futures = new ArrayList<>(agencies.size());
        try {
            for (CreditAgency agency : agencies) {
                futures.add(completion.submit(() -> client.call(agency, request)));
            }
            List<RiskScore> scores = new ArrayList<>(agencies.size());
            for (int i = 0; i < agencies.size(); i++) {
                scores.add(completion.take().get());
            }
            return scores;
        } catch (RejectedExecutionException e) {
            throw new IllegalStateException(name() + " engine is closed", e);
        } catch (ExecutionException e) {
            throw unwrap(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScoringServiceException("Scoring of request was interrupted", e);
        } finally {
            futures.forEach(future -> future.cancel(true));
        }
    }

    protected static RuntimeException unwrap(Throwable failure) {
        Throwable cause = failure;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
                && cause.getCause() != null) {
            cause = cause.getCause();
        }
        if (cause instanceof RuntimeException runtime) {
            return runtime;
        }
        if (cause instanceof Error error) {
            throw error;
        }
        return new ScoringServiceException("Agency call failed", cause);
    }

    protected static void shutdownGracefully(ExecutorService executor) {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(SHUTDOWN_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
