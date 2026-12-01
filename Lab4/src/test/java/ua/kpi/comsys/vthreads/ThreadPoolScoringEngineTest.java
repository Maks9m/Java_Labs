package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class ThreadPoolScoringEngineTest {

    @Test
    void callsAgenciesOnNamedPlatformThreads() {
        StubAgency agency = StubAgency.scoring("A", 700);
        try (ThreadPoolScoringEngine engine = new ThreadPoolScoringEngine(List.of(agency))) {
            engine.evaluateRequest(TestRequests.valid());
            Thread worker = agency.threads.peek();
            assertFalse(worker.isVirtual());
            assertTrue(worker.getName().startsWith(ThreadPoolScoringEngine.THREAD_PREFIX), worker.getName());
        }
    }

    @Test
    @Timeout(10)
    void poolSizeLimitsConcurrency() {
        List<CreditAgency> agencies = List.of(
                StubAgency.scoring("A", 700).withDelay(100),
                StubAgency.scoring("B", 700).withDelay(100),
                StubAgency.scoring("C", 700).withDelay(100));
        try (ThreadPoolScoringEngine engine = new ThreadPoolScoringEngine(agencies)) {
            long start = System.nanoTime();
            try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int i = 0; i < 20; i++) {
                    clients.submit(() -> engine.evaluateRequest(TestRequests.valid()));
                }
            }
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;
            // 60 викликів по 100 мс на 10 потоках — щонайменше 6 «хвиль» по 100 мс.
            assertTrue(elapsedMs >= 550, "pool did not limit concurrency: " + elapsedMs + " ms");
        }
    }

    @Test
    void closeStopsPoolThreads() throws InterruptedException {
        StubAgency agency = StubAgency.scoring("A", 700);
        ThreadPoolScoringEngine engine = new ThreadPoolScoringEngine(List.of(agency));
        engine.evaluateRequest(TestRequests.valid());
        Thread worker = agency.threads.peek();

        engine.close();
        worker.join(1_000);
        assertFalse(worker.isAlive(), "pool thread still alive after close()");
    }
}
