package ua.kpi.comsys.vthreads;

/**
 * Сервіс фінансового скорингу позичальників.
 */
public interface FinancialScoringEngine {

    /**
     * Валідує заявку, паралельно опитує агентства і формує вердикт.
     *
     * @throws IllegalArgumentException якщо заявка не проходить валідацію
     * @throws ScoringServiceException  якщо агентство недоступне після всіх спроб
     * @throws IllegalStateException    якщо сервіс уже закрито
     */
    ScoringVerdict evaluateRequest(CreditRequest request);
}
