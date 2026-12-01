package ua.kpi.comsys.vthreads;

/**
 * Збій під час опитування агентств: агентство недоступне після всіх спроб
 * або обробку заявки перервано.
 */
public class ScoringServiceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ScoringServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
