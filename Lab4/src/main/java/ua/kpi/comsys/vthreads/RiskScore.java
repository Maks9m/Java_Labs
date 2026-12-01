package ua.kpi.comsys.vthreads;

public record RiskScore(
        String agencyName,
        int score,
        boolean isBlacklisted
) {

    public static final int MIN_SCORE = 300;
    public static final int MAX_SCORE = 850;

    public RiskScore {
        if (agencyName == null || agencyName.isBlank()) {
            throw new IllegalArgumentException("agencyName must not be blank");
        }
        if (score < MIN_SCORE || score > MAX_SCORE) {
            throw new IllegalArgumentException(
                    "score must be in [%d, %d], got %d".formatted(MIN_SCORE, MAX_SCORE, score));
        }
    }
}
