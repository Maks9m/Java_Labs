package ua.kpi.comsys.java;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ua.kpi.comsys.polyglot.java.JavaProductRepository;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.ProductRepositoryExtensionsKt;

class JavaInteropTest {

    private final JavaProductRepository repo = new JavaProductRepository(
            Map.of(1L, new BigDecimal("100.00"), 2L, new BigDecimal("50.50")), Duration.ZERO, Duration.ZERO);

    @Test
    void extensionIsCallableAsStaticMethodOfKtClass() {
        assertEquals("<< STORE: KPI-COMSYS-MAIN >>", ProductRepositoryExtensionsKt.storeHeader(repo));
    }

    @Test
    void facadeUsesKotlinDefaultsThroughJvmOverloads() {
        try (var service = ProductCatalogOptimizer.create(repo)) {
            PricingSummary summary = service.calculateBatchValueAsync(List.of(1L, 2L, 3L)).join();

            assertEquals(new PricingSummary(3, new BigDecimal("160.50"), List.of(ProductCatalogOptimizer.ALL_CATEGORIES)),
                    summary);
        }
    }

    @Test
    void facadeAcceptsExplicitArguments() {
        try (var service = ProductCatalogOptimizer.create(repo)) {
            var summary = service.calculateBatchValueAsync(List.of(1L, 9L), BigDecimal.ONE, "BOOKS").join();

            assertEquals(new PricingSummary(2, new BigDecimal("101.00"), List.of("BOOKS")), summary);
        }
    }

    @Test
    void facadeThrowsDeclaredIllegalArgumentExceptionSynchronously() {
        try (var service = ProductCatalogOptimizer.create(repo)) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.calculateBatchValueAsync(List.of(1L), new BigDecimal("-1")));
            assertThrows(IllegalArgumentException.class,
                    () -> service.calculateBatchValueAsync(List.of(0L)));
        }
    }

    @Test
    void hybridAppRunsEndToEnd() {
        HybridApp.main(new String[0]);
    }
}
