package ua.kpi.comsys.vthreads;

import java.util.List;

/**
 * Три оціночні агентства з умови: Bureau CreditHistory, BankInternalScoring, BlacklistRegistry.
 */
public final class CreditAgencies {

    public static final String CREDIT_HISTORY = "Bureau CreditHistory";
    public static final String BANK_INTERNAL_SCORING = "BankInternalScoring";
    public static final String BLACKLIST_REGISTRY = "BlacklistRegistry";

    private CreditAgencies() {
    }

    /**
     * @param latency     профіль затримки для всіх трьох агентств
     * @param failureRate ймовірність I/O-збою одного виклику
     */
    public static List<CreditAgency> simulated(LatencyProfile latency, double failureRate) {
        return List.of(
                new SimulatedCreditAgency(CREDIT_HISTORY, latency, failureRate, 0.01),
                new SimulatedCreditAgency(BANK_INTERNAL_SCORING, latency, failureRate, 0.01),
                new SimulatedCreditAgency(BLACKLIST_REGISTRY, latency, failureRate, 0.05));
    }
}
