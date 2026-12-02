package ua.kpi.comsys.polyglot.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PricingSummaryTest {

    @Test
    @SuppressWarnings("DataFlowIssue")
    void rejectsNullComponents() {
        assertThrows(NullPointerException.class, () -> new PricingSummary(1, null, List.of("ALL")));
        assertThrows(NullPointerException.class, () -> new PricingSummary(1, BigDecimal.ONE, null));
    }

    @Test
    void rejectsNegativeValues() {
        assertThrows(IllegalArgumentException.class, () -> new PricingSummary(-1, BigDecimal.ONE, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new PricingSummary(1, new BigDecimal("-0.01"), List.of()));
    }

    @Test
    void defensivelyCopiesCategories() {
        var categories = new ArrayList<>(List.of("ALL"));
        var summary = new PricingSummary(1, BigDecimal.TEN, categories);

        categories.add("OTHER");

        assertEquals(List.of("ALL"), summary.categories());
    }
}
