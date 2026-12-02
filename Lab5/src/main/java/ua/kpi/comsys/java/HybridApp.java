package ua.kpi.comsys.java;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import ua.kpi.comsys.polyglot.java.JavaProductRepository;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.ProductRepositoryExtensionsKt;

public class HybridApp {
    private static final List<Long> PRODUCT_IDS = List.of(101L, 102L, 103L, 104L, 105L, 999L);

    public static void main(String[] args) {
        System.out.println("=== Java 25 - Kotlin Polyglot Interop Application ===");

        var repo = new JavaProductRepository();

        String badge = ProductRepositoryExtensionsKt.storeHeader(repo);
        System.out.println("Extension Result: " + badge);

        try (var service = ProductCatalogOptimizer.create(repo)) {
            long startNanos = System.nanoTime();
            CompletableFuture<PricingSummary> future = service.calculateBatchValueAsync(PRODUCT_IDS);

            var result = future.join();
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
            System.out.println("Processed result; " + result);
            System.out.printf("Parallel lookup of %d products took %d ms (sequential would take >= %d ms)%n",
                    PRODUCT_IDS.size(), elapsedMs,
                    PRODUCT_IDS.size() * JavaProductRepository.MIN_LATENCY.toMillis());

            var electronics = service.calculateBatchValueAsync(List.of(101L, 105L, 404L), BigDecimal.ONE, "ELECTRONICS");
            System.out.println("Custom arguments result; " + electronics.join());

            try {
                service.calculateBatchValueAsync(PRODUCT_IDS, new BigDecimal("-1"));
            } catch (IllegalArgumentException e) {
                System.out.println("Rejected invalid request: " + e.getMessage());
            }
        }
    }
}
