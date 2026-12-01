package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;

/**
 * Заявка позичальника на кредит.
 *
 * <p>Запис не перевіряє себе сам: правила валідації застосовує сервіс на кроці 1
 * через {@link CreditRequestValidator}.
 */
public record CreditRequest(
        String taxId,
        BigDecimal requestedAmount,
        int termMonths
) {}
