package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Модель 3: віртуальні потоки через {@link Executors#newVirtualThreadPerTaskExecutor()}.
 *
 * <p>Кожна заявка отримує власний executor у try-with-resources: на кожен виклик агентства
 * стартує новий віртуальний потік, а {@code close()} executor'а не повертає керування,
 * доки всі ці потоки не завершаться. Тому після виходу з {@link #evaluateRequest} жоден
 * потік заявки не лишається живим — ні при успіху, ні при збої (решту задач скасовує
 * {@link #fetchInParallel}). Під час {@link Thread#sleep} віртуальний потік відпускає
 * потік-носій, тож десятки тисяч одночасних викликів обслуговує кілька потоків ОС.
 */
public final class VirtualThreadScoringEngine extends AbstractScoringEngine {

    private volatile boolean closed;

    public VirtualThreadScoringEngine(List<CreditAgency> agencies) {
        this(agencies, RetryPolicy.DEFAULT);
    }

    public VirtualThreadScoringEngine(List<CreditAgency> agencies, RetryPolicy retryPolicy) {
        super(agencies, retryPolicy);
    }

    @Override
    public String name() {
        return "VirtualThreads";
    }

    @Override
    protected List<RiskScore> collectScores(CreditRequest request) {
        if (closed) {
            throw new IllegalStateException(name() + " engine is closed");
        }
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            return fetchInParallel(executor, request);
        }
    }

    /** Довготривалих ресурсів немає: заявки, що вже виконуються, завершаться самі. */
    @Override
    public void close() {
        closed = true;
    }
}
