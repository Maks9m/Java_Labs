package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.UUID;

/**
 * Кроки 3–4: обчислення фінального бала, перевірка стоп-факторів і формування вердикту.
 * Спільні для всіх трьох моделей виконання.
 */
public final class ScoringRules {

    public static final int APPROVAL_THRESHOLD = 650;
    public static final String TRACE_PREFIX = "TRACE-FIN-";

    private ScoringRules() {
    }

    /**
     * @param startNanos значення {@link System#nanoTime()} на початку обробки заявки
     */
    public static ScoringVerdict verdict(CreditRequest request, List<RiskScore> scores, long startNanos) {
        if (scores.isEmpty()) {
            throw new IllegalArgumentException("At least one risk score is required");
        }
        boolean blacklisted = scores.stream().anyMatch(RiskScore::isBlacklisted);
        int average = scores.stream().mapToInt(RiskScore::score).sum() / scores.size();

        int finalScore = blacklisted ? 0 : average;
        boolean approved = !blacklisted && finalScore >= APPROVAL_THRESHOLD;
        long processingTimeMs = (System.nanoTime() - startNanos) / 1_000_000;

        return new ScoringVerdict(TRACE_PREFIX + UUID.randomUUID(), request, finalScore, approved, processingTimeMs);
    }
}
