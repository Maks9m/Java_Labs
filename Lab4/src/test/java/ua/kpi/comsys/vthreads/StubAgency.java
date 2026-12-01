package ua.kpi.comsys.vthreads;

import java.io.IOException;
import java.net.ConnectException;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Передбачуване агентство для тестів: фіксований бал, затримка та кількість збоїв перед успіхом.
 */
final class StubAgency implements CreditAgency {

    private final String name;
    private final int score;
    private final boolean blacklisted;
    private final long delayMs;
    private final AtomicInteger failuresLeft;

    final AtomicInteger calls = new AtomicInteger();
    final Queue<Thread> threads = new ConcurrentLinkedQueue<>();

    private StubAgency(String name, int score, boolean blacklisted, long delayMs, int failures) {
        this.name = name;
        this.score = score;
        this.blacklisted = blacklisted;
        this.delayMs = delayMs;
        this.failuresLeft = new AtomicInteger(failures);
    }

    static StubAgency scoring(String name, int score) {
        return new StubAgency(name, score, false, 0, 0);
    }

    static StubAgency blacklisted(String name, int score) {
        return new StubAgency(name, score, true, 0, 0);
    }

    StubAgency withDelay(long millis) {
        return new StubAgency(name, score, blacklisted, millis, failuresLeft.get());
    }

    /** Перші {@code times} викликів завершуються {@link ConnectException}. */
    StubAgency failing(int times) {
        return new StubAgency(name, score, blacklisted, delayMs, times);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public RiskScore assess(CreditRequest request) throws IOException, InterruptedException {
        calls.incrementAndGet();
        threads.add(Thread.currentThread());
        if (delayMs > 0) {
            Thread.sleep(delayMs);
        }
        if (failuresLeft.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
            throw new ConnectException(name + ": connection refused");
        }
        return new RiskScore(name, score, blacklisted);
    }
}
