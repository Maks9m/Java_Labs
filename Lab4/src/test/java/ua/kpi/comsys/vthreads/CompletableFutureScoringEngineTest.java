package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(10)
class CompletableFutureScoringEngineTest {

    @Test
    void asyncEvaluationDoesNotBlockCaller() throws Exception {
        List<CreditAgency> agencies = List.of(
                StubAgency.scoring("A", 700).withDelay(300),
                StubAgency.scoring("B", 700).withDelay(300),
                StubAgency.scoring("C", 700).withDelay(300));
        try (CompletableFutureScoringEngine engine = new CompletableFutureScoringEngine(agencies)) {
            long start = System.nanoTime();
            CompletableFuture<ScoringVerdict> future = engine.evaluateRequestAsync(TestRequests.valid());
            long submitMs = (System.nanoTime() - start) / 1_000_000;

            assertTrue(submitMs < 100, "evaluateRequestAsync blocked for " + submitMs + " ms");
            assertFalse(future.isDone());
            ScoringVerdict verdict = future.get();
            assertEquals(700, verdict.finalScore());
            assertTrue(verdict.approved());
        }
    }

    @Test
    void callsAgenciesOnNamedPoolThreads() {
        StubAgency agency = StubAgency.scoring("A", 700);
        try (CompletableFutureScoringEngine engine = new CompletableFutureScoringEngine(List.of(agency))) {
            engine.evaluateRequest(TestRequests.valid());
            Thread worker = agency.threads.peek();
            assertFalse(worker.isVirtual());
            assertTrue(worker.getName().startsWith(CompletableFutureScoringEngine.THREAD_PREFIX), worker.getName());
        }
    }

    @Test
    void asyncFailureCompletesExceptionally() {
        StubAgency broken = StubAgency.scoring("Broken", 700).failing(Integer.MAX_VALUE);
        try (CompletableFutureScoringEngine engine =
                     new CompletableFutureScoringEngine(List.of(broken), 4, TestRequests.NO_BACKOFF)) {
            CompletableFuture<ScoringVerdict> future = engine.evaluateRequestAsync(TestRequests.valid());
            ExecutionException e = assertThrows(ExecutionException.class, future::get);
            assertInstanceOf(ScoringServiceException.class, e.getCause());
        }
    }

    @Test
    void asyncValidationFailsImmediately() {
        try (CompletableFutureScoringEngine engine =
                     new CompletableFutureScoringEngine(List.of(StubAgency.scoring("A", 700)))) {
            assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequestAsync(
                    new CreditRequest("1234567890", new BigDecimal("1000000.01"), 12)));
        }
    }
}
