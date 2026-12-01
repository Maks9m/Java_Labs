package ua.kpi.comsys.vthreads;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Імітація агентства з блокуючою затримкою ({@link Thread#sleep}), випадковим рейтингом
 * у межах [300, 850] та керованою ймовірністю збоїв.
 *
 * <p>Збій із ймовірністю {@code failureRate} буває двох видів порівну: швидка відмова
 * з'єднання ({@link ConnectException}) або зависання до тайм-ауту читання
 * ({@link SocketTimeoutException}). Тайм-аут обробляє саме агентство, як це робить
 * HTTP-клієнт, тож час очікування в черзі пулу на нього не впливає.
 */
public final class SimulatedCreditAgency implements CreditAgency {

    private final String name;
    private final LatencyProfile latency;
    private final double failureRate;
    private final double blacklistRate;

    public SimulatedCreditAgency(String name, LatencyProfile latency, double failureRate, double blacklistRate) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        this.name = name;
        this.latency = Objects.requireNonNull(latency, "latency");
        this.failureRate = requireProbability(failureRate, "failureRate");
        this.blacklistRate = requireProbability(blacklistRate, "blacklistRate");
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public RiskScore assess(CreditRequest request) throws IOException, InterruptedException {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long timeoutMs = latency.readTimeout().toMillis();

        if (random.nextDouble() < failureRate) {
            if (random.nextBoolean()) {
                Thread.sleep(timeoutMs);
                throw new SocketTimeoutException(name + " did not respond within " + timeoutMs + " ms");
            }
            Thread.sleep(random.nextLong(5, 50));
            throw new ConnectException(name + ": connection refused");
        }

        long delayMs = random.nextLong(latency.min().toMillis(), latency.max().toMillis() + 1);
        if (delayMs > timeoutMs) {
            Thread.sleep(timeoutMs);
            throw new SocketTimeoutException(name + " did not respond within " + timeoutMs + " ms");
        }
        Thread.sleep(delayMs);

        int score = random.nextInt(RiskScore.MIN_SCORE, RiskScore.MAX_SCORE + 1);
        boolean blacklisted = random.nextDouble() < blacklistRate;
        return new RiskScore(name, score, blacklisted);
    }

    private static double requireProbability(double value, String field) {
        if (!(value >= 0.0 && value <= 1.0)) {
            throw new IllegalArgumentException(field + " must be in [0, 1], got " + value);
        }
        return value;
    }
}
