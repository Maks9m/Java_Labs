package ua.kpi.comsys.polyglot.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductBatchQueryTest {

    @Test
    @SuppressWarnings("DataFlowIssue")
    void rejectsNullComponents() {
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(null, "ALL"));
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(List.of(1L), null));
    }

    @Test
    void rejectsNullElementsInIdList() {
        var idsWithNull = Arrays.asList(1L, null);
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(idsWithNull, "ALL"));
    }

    @Test
    void rejectsNonPositiveIds() {
        assertThrows(IllegalArgumentException.class, () -> new ProductBatchQuery(List.of(1L, 0L), "ALL"));
        assertThrows(IllegalArgumentException.class, () -> new ProductBatchQuery(List.of(-5L), "ALL"));
    }

    @Test
    void rejectsBlankCategory() {
        assertThrows(IllegalArgumentException.class, () -> new ProductBatchQuery(List.of(1L), "  "));
    }

    @Test
    void defensivelyCopiesIdList() {
        var ids = new ArrayList<>(List.of(1L, 2L));
        var query = new ProductBatchQuery(ids, "ALL");

        ids.add(3L);

        assertEquals(List.of(1L, 2L), query.productIds());
        assertThrows(UnsupportedOperationException.class, () -> query.productIds().add(4L));
    }
}
