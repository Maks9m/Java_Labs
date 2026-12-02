package ua.kpi.comsys.polyglot.java;

import java.util.List;
import java.util.Objects;

public record ProductBatchQuery(
        List<Long> productIds,
        String categoryFilter
) {
    public ProductBatchQuery {
        Objects.requireNonNull(productIds, "Product IDs list required");
        Objects.requireNonNull(categoryFilter, "Category filter required");
        productIds = List.copyOf(productIds);
        for (long id : productIds) {
            if (id <= 0) {
                throw new IllegalArgumentException("Product ID must be positive: " + id);
            }
        }
        if (categoryFilter.isBlank()) {
            throw new IllegalArgumentException("Category filter must not be blank");
        }
    }
}
