package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

/**
 * Генерує валідні заявки для навантажувального тесту. Заявки створюються заздалегідь,
 * щоб їх генерація не потрапляла у виміряний час.
 */
public final class CreditRequestGenerator {

    private final Random random;

    public CreditRequestGenerator(long seed) {
        this.random = new Random(seed);
    }

    public List<CreditRequest> generate(int count) {
        return Stream.generate(this::next).limit(count).toList();
    }

    public CreditRequest next() {
        String taxId = "%010d".formatted(random.nextLong(10_000_000_000L));
        double amount = random.nextDouble(
                CreditRequestValidator.MIN_AMOUNT.doubleValue(), CreditRequestValidator.MAX_AMOUNT.doubleValue());
        int term = random.nextInt(CreditRequestValidator.MIN_TERM_MONTHS, CreditRequestValidator.MAX_TERM_MONTHS + 1);
        return new CreditRequest(taxId, BigDecimal.valueOf(amount).setScale(2, RoundingMode.DOWN), term);
    }
}
