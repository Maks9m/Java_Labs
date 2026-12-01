package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Однаковий бізнес-сценарій для всіх трьох моделей виконання.
 */
@Timeout(10)
class ScoringEngineContractTest {

    static Stream<Named<Function<List<CreditAgency>, AbstractScoringEngine>>> engines() {
        return Stream.of(
                Named.of("ThreadPool", agencies -> new ThreadPoolScoringEngine(agencies, 10, TestRequests.NO_BACKOFF)),
                Named.of("CompletableFuture",
                        agencies -> new CompletableFutureScoringEngine(agencies, 10, TestRequests.NO_BACKOFF)),
                Named.of("VirtualThreads", agencies -> new VirtualThreadScoringEngine(agencies, TestRequests.NO_BACKOFF)));
    }

    @ParameterizedTest
    @MethodSource("engines")
    void approvesWhenAverageAtLeast650(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        List<CreditAgency> agencies = List.of(
                StubAgency.scoring("A", 600), StubAgency.scoring("B", 650), StubAgency.scoring("C", 700));
        try (AbstractScoringEngine engine = factory.apply(agencies)) {
            CreditRequest request = TestRequests.valid();
            ScoringVerdict verdict = engine.evaluateRequest(request);

            assertSame(request, verdict.request());
            assertEquals(650, verdict.finalScore());
            assertTrue(verdict.approved());
            assertTrue(verdict.traceId().startsWith("TRACE-FIN-"));
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void rejectsWhenAverageBelow650(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        List<CreditAgency> agencies = List.of(
                StubAgency.scoring("A", 649), StubAgency.scoring("B", 649), StubAgency.scoring("C", 649));
        try (AbstractScoringEngine engine = factory.apply(agencies)) {
            ScoringVerdict verdict = engine.evaluateRequest(TestRequests.valid());
            assertEquals(649, verdict.finalScore());
            assertFalse(verdict.approved());
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void blacklistZeroesScore(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        List<CreditAgency> agencies = List.of(
                StubAgency.scoring("A", 850), StubAgency.scoring("B", 850), StubAgency.blacklisted("C", 850));
        try (AbstractScoringEngine engine = factory.apply(agencies)) {
            ScoringVerdict verdict = engine.evaluateRequest(TestRequests.valid());
            assertEquals(0, verdict.finalScore());
            assertFalse(verdict.approved());
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void queriesAgenciesInParallel(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        List<StubAgency> agencies = List.of(
                StubAgency.scoring("A", 700).withDelay(300),
                StubAgency.scoring("B", 700).withDelay(300),
                StubAgency.scoring("C", 700).withDelay(300));
        try (AbstractScoringEngine engine = factory.apply(List.copyOf(agencies))) {
            ScoringVerdict verdict = engine.evaluateRequest(TestRequests.valid());

            assertTrue(verdict.processingTimeMs() >= 300, "took " + verdict.processingTimeMs());
            // Послідовне виконання зайняло б щонайменше 900 мс.
            assertTrue(verdict.processingTimeMs() < 850, "sequential? took " + verdict.processingTimeMs());
            agencies.forEach(agency -> assertEquals(1, agency.calls.get()));
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void invalidRequestFailsBeforeAnyAgencyCall(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        StubAgency agency = StubAgency.scoring("A", 700);
        try (AbstractScoringEngine engine = factory.apply(List.of(agency))) {
            assertThrows(IllegalArgumentException.class,
                    () -> engine.evaluateRequest(new CreditRequest("12345", new BigDecimal("5000"), 12)));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.evaluateRequest(new CreditRequest("1234567890", new BigDecimal("999.99"), 12)));
            assertThrows(IllegalArgumentException.class,
                    () -> engine.evaluateRequest(new CreditRequest("1234567890", new BigDecimal("5000"), 121)));
            assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequest(null));
            assertEquals(0, agency.calls.get());
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void retriesTransientIoFailure(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        StubAgency flaky = StubAgency.scoring("Flaky", 700).failing(1);
        List<CreditAgency> agencies = List.of(StubAgency.scoring("A", 700), StubAgency.scoring("B", 700), flaky);
        try (AbstractScoringEngine engine = factory.apply(agencies)) {
            ScoringVerdict verdict = engine.evaluateRequest(TestRequests.valid());
            assertTrue(verdict.approved());
            assertEquals(2, flaky.calls.get());
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void persistentIoFailureThrowsScoringServiceException(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        StubAgency broken = StubAgency.scoring("Broken", 700).failing(Integer.MAX_VALUE);
        List<CreditAgency> agencies = List.of(StubAgency.scoring("A", 700), StubAgency.scoring("B", 700), broken);
        try (AbstractScoringEngine engine = factory.apply(agencies)) {
            ScoringServiceException e = assertThrows(ScoringServiceException.class,
                    () -> engine.evaluateRequest(TestRequests.valid()));
            assertTrue(e.getMessage().contains("Broken"), e.getMessage());
            assertInstanceOf(ConnectException.class, e.getCause());
            assertEquals(2, broken.calls.get());
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void failsFastWithoutWaitingForSlowAgencies(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        StubAgency broken = StubAgency.scoring("Broken", 700).failing(Integer.MAX_VALUE);
        List<CreditAgency> agencies = List.of(StubAgency.scoring("Slow", 700).withDelay(5_000), broken);
        try (AbstractScoringEngine engine = factory.apply(agencies)) {
            long start = System.nanoTime();
            assertThrows(ScoringServiceException.class, () -> engine.evaluateRequest(TestRequests.valid()));
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            assertTrue(elapsedMs < 2_500, "waited for slow agency: " + elapsedMs + " ms");
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void hangingAgencyIsCutOffByReadTimeout(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        LatencyProfile hanging = new LatencyProfile(Duration.ofSeconds(30), Duration.ofSeconds(30), Duration.ofMillis(100));
        List<CreditAgency> agencies = List.of(
                StubAgency.scoring("A", 700), new SimulatedCreditAgency("Hanging", hanging, 0.0, 0.0));
        try (AbstractScoringEngine engine = factory.apply(agencies)) {
            long start = System.nanoTime();
            ScoringServiceException e = assertThrows(ScoringServiceException.class,
                    () -> engine.evaluateRequest(TestRequests.valid()));
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;

            assertInstanceOf(SocketTimeoutException.class, e.getCause());
            // 2 спроби по 100 мс тайм-ауту замість 30 с очікування.
            assertTrue(elapsedMs >= 200 && elapsedMs < 5_000, "took " + elapsedMs + " ms");
        }
    }

    @ParameterizedTest
    @MethodSource("engines")
    void rejectsRequestsAfterClose(Function<List<CreditAgency>, AbstractScoringEngine> factory) {
        AbstractScoringEngine engine = factory.apply(List.of(StubAgency.scoring("A", 700)));
        engine.close();
        assertThrows(IllegalStateException.class, () -> engine.evaluateRequest(TestRequests.valid()));
    }
}
