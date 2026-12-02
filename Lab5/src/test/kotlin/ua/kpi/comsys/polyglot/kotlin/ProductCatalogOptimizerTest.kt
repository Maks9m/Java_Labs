package ua.kpi.comsys.polyglot.kotlin

import java.math.BigDecimal
import java.time.Duration
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import ua.kpi.comsys.polyglot.java.JavaProductRepository
import ua.kpi.comsys.polyglot.java.PricingSummary
import ua.kpi.comsys.polyglot.java.ProductBatchQuery

class ProductCatalogOptimizerTest {

    private val catalog = mapOf(
        1L to BigDecimal("100.00"),
        2L to BigDecimal("250.25"),
        3L to BigDecimal("49.75"),
    )

    private val optimizers = mutableListOf<ProductCatalogOptimizer>()

    private fun optimizer(repository: JavaProductRepository) =
        ProductCatalogOptimizer(repository).also(optimizers::add)

    @AfterEach
    fun closeOptimizers() = optimizers.forEach(ProductCatalogOptimizer::close)

    @Test
    fun `sums known prices and falls back to default for unknown ids`() = runBlocking {
        val service = optimizer(JavaProductRepository(catalog, Duration.ZERO, Duration.ZERO))

        val summary = service.calculateBatchValue(ProductBatchQuery(listOf(1L, 2L, 3L, 404L), "TOOLS"), BigDecimal.ONE)

        assertEquals(PricingSummary(4, BigDecimal("401.00"), listOf("TOOLS")), summary)
    }

    @Test
    fun `empty batch yields zero total`() = runBlocking {
        val service = optimizer(JavaProductRepository(catalog, Duration.ZERO, Duration.ZERO))

        val summary = service.calculateBatchValue(ProductBatchQuery(emptyList(), "ALL"), BigDecimal.TEN)

        assertEquals(PricingSummary(0, BigDecimal.ZERO, listOf("ALL")), summary)
    }

    @Test
    fun `every lookup runs on a virtual thread`() = runBlocking {
        val repository = RecordingRepository(catalog)
        val service = optimizer(repository)

        service.calculateBatchValue(ProductBatchQuery(listOf(1L, 2L, 3L, 4L), "ALL"), BigDecimal.ONE)

        assertEquals(4, repository.lookupThreads.size)
        assertTrue(repository.lookupThreads.all(Thread::isVirtual), "${repository.lookupThreads}")
    }

    @Test
    fun `lookups run concurrently instead of one after another`() = runBlocking {
        val ids = (1L..50L).toList()
        val allStarted = CountDownLatch(ids.size)
        val repository = object : JavaProductRepository(catalog, Duration.ZERO, Duration.ZERO) {
            override fun findBasePrice(productId: Long): BigDecimal? {
                allStarted.countDown()
                // Only returns true if every lookup is in flight at the same time.
                check(allStarted.await(10, TimeUnit.SECONDS)) { "Lookups were not executed in parallel" }
                return super.findBasePrice(productId)
            }
        }

        val summary = optimizer(repository).calculateBatchValue(ProductBatchQuery(ids, "ALL"), BigDecimal.ONE)

        assertEquals(ids.size, summary.processedCount())
    }

    @Test
    fun `parallel batch with real latency takes about one lookup instead of their sum`() {
        val ids = (1L..20L).toList()
        val service = optimizer(JavaProductRepository(catalog, Duration.ofMillis(200), Duration.ofMillis(200)))

        val startNanos = System.nanoTime()
        service.calculateBatchValueAsync(ids).get(10, TimeUnit.SECONDS)
        val elapsedMs = Duration.ofNanos(System.nanoTime() - startNanos).toMillis()

        assertTrue(elapsedMs < ids.size * 200L / 2, "took $elapsedMs ms, sequential would be ${ids.size * 200} ms")
    }

    @Test
    fun `failure of one lookup fails the whole batch`() {
        val repository = object : JavaProductRepository(catalog, Duration.ZERO, Duration.ZERO) {
            override fun findBasePrice(productId: Long): BigDecimal? =
                if (productId == 13L) error("storage offline") else super.findBasePrice(productId)
        }

        val failure = assertThrows<ExecutionException> {
            optimizer(repository).calculateBatchValueAsync(listOf(1L, 13L, 2L)).get(5, TimeUnit.SECONDS)
        }

        assertInstanceOf(IllegalStateException::class.java, failure.cause)
        assertEquals("storage offline", failure.cause?.message)
    }

    @Test
    fun `cancelling the future interrupts blocked lookups`() {
        val started = CountDownLatch(1)
        val interrupted = CountDownLatch(1)
        val repository = object : JavaProductRepository(catalog, Duration.ofSeconds(30), Duration.ofSeconds(30)) {
            override fun findBasePrice(productId: Long): BigDecimal? {
                started.countDown()
                try {
                    return super.findBasePrice(productId)
                } catch (e: CancellationException) {
                    interrupted.countDown()
                    throw e
                }
            }
        }
        val future = optimizer(repository).calculateBatchValueAsync(listOf(1L))
        assertTrue(started.await(5, TimeUnit.SECONDS))

        future.cancel(true)

        assertTrue(interrupted.await(5, TimeUnit.SECONDS), "lookup was not interrupted")
    }

    @Test
    fun `async facade applies default price and category`() {
        val service = optimizer(JavaProductRepository(catalog, Duration.ZERO, Duration.ZERO))

        val summary = service.calculateBatchValueAsync(listOf(1L, 99L)).get(5, TimeUnit.SECONDS)

        assertEquals(
            PricingSummary(2, BigDecimal("110.00"), listOf(ProductCatalogOptimizer.ALL_CATEGORIES)),
            summary,
        )
    }

    @Test
    fun `async facade rejects invalid input before starting work`() {
        val repository = RecordingRepository(catalog)
        val service = optimizer(repository)

        assertThrows<IllegalArgumentException> { service.calculateBatchValueAsync(listOf(1L), BigDecimal("-0.01")) }
        assertThrows<IllegalArgumentException> { service.calculateBatchValueAsync(listOf(-1L)) }
        assertThrows<IllegalArgumentException> { service.calculateBatchValueAsync(listOf(1L), BigDecimal.ONE, " ") }
        assertTrue(repository.lookupThreads.isEmpty())
    }

    @Test
    fun `companion factory creates a working optimizer`() {
        ProductCatalogOptimizer.create(JavaProductRepository(catalog, Duration.ZERO, Duration.ZERO)).use { service ->
            val summary = service.calculateBatchValueAsync(listOf(3L)).get(5, TimeUnit.SECONDS)

            assertEquals(BigDecimal("49.75"), summary.totalCatalogValue())
        }
    }

    private class RecordingRepository(catalog: Map<Long, BigDecimal>) :
        JavaProductRepository(catalog, Duration.ZERO, Duration.ZERO) {
        val lookupThreads = ConcurrentLinkedQueue<Thread>()

        override fun findBasePrice(productId: Long): BigDecimal? {
            lookupThreads += Thread.currentThread()
            return super.findBasePrice(productId)
        }
    }
}
