package ua.kpi.comsys.vthreads;

/**
 * Підсумкове рішення щодо кредитної заявки.
 *
 * @param traceId          ідентифікатор трасування у форматі {@code TRACE-FIN-<UUID>}
 * @param request          заявка, за якою прийнято рішення
 * @param finalScore       середній бал агентств або 0, якщо спрацював стоп-фактор
 * @param approved         чи схвалено заявку
 * @param processingTimeMs час обробки заявки сервісом у мілісекундах
 */
public record ScoringVerdict(
        String traceId,
        CreditRequest request,
        int finalScore,
        boolean approved,
        long processingTimeMs
) {}
