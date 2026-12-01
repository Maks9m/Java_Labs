package ua.kpi.comsys.vthreads;

import java.io.IOException;
import java.util.Objects;

/**
 * Викликає агентство з повторними спробами за {@link RetryPolicy}.
 * Виконується в робочому потоці моделі (платформному або віртуальному).
 */
final class ResilientAgencyClient {

    private final RetryPolicy policy;

    ResilientAgencyClient(RetryPolicy policy) {
        this.policy = Objects.requireNonNull(policy, "policy");
    }

    /**
     * @throws ScoringServiceException якщо всі спроби завершились I/O-збоєм
     * @throws InterruptedException    якщо потік перервано (наприклад, при скасуванні заявки)
     */
    RiskScore call(CreditAgency agency, CreditRequest request) throws InterruptedException {
        IOException lastFailure = null;
        for (int attempt = 1; attempt <= policy.maxAttempts(); attempt++) {
            try {
                return Objects.requireNonNull(agency.assess(request),
                        () -> agency.name() + " returned null score");
            } catch (IOException e) {
                if (lastFailure != null) {
                    e.addSuppressed(lastFailure);
                }
                lastFailure = e;
                if (attempt < policy.maxAttempts() && policy.backoff().isPositive()) {
                    Thread.sleep(policy.backoff());
                }
            }
        }
        throw new ScoringServiceException("%s is unavailable after %d attempt(s)"
                .formatted(agency.name(), policy.maxAttempts()), lastFailure);
    }
}
