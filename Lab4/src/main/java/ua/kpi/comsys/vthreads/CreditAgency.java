package ua.kpi.comsys.vthreads;

import java.io.IOException;

/**
 * Зовнішнє оціночне агентство. Виклик блокує потік на час мережевої взаємодії.
 */
public interface CreditAgency {

    String name();

    /**
     * @throws IOException          мережевий збій або перевищення тайм-ауту читання
     * @throws InterruptedException якщо потік перервано під час очікування відповіді
     */
    RiskScore assess(CreditRequest request) throws IOException, InterruptedException;
}
