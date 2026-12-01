package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class VirtualThreadScoringEngineTest {

    @Test
    void callsAgenciesOnVirtualThreads() {
        StubAgency agency = StubAgency.scoring("A", 700);
        try (VirtualThreadScoringEngine engine = new VirtualThreadScoringEngine(List.of(agency))) {
            engine.evaluateRequest(TestRequests.valid());
            assertTrue(agency.threads.peek().isVirtual());
        }
    }

    @Test
    @Timeout(5)
    void noAgencyThreadOutlivesFailedRequest() {
        StubAgency slow = StubAgency.scoring("Slow", 700).withDelay(10_000);
        StubAgency broken = StubAgency.scoring("Broken", 700).failing(Integer.MAX_VALUE);
        try (VirtualThreadScoringEngine engine =
                     new VirtualThreadScoringEngine(List.of(slow, broken), TestRequests.NO_BACKOFF)) {
            assertThrows(ScoringServiceException.class, () -> engine.evaluateRequest(TestRequests.valid()));

            // close() executor'а заявки чекає завершення всіх задач, тож потік повільного агентства
            // вже перерваний і завершений на момент виходу з evaluateRequest.
            Thread slowThread = slow.threads.peek();
            assertFalse(slowThread.isAlive(), "virtual thread leaked: " + slowThread);
        }
    }

    @Test
    @Timeout(15)
    void handlesTenThousandConcurrentRequestsWithFewPlatformThreads() {
        List<CreditAgency> agencies = List.of(
                StubAgency.scoring("A", 700).withDelay(200),
                StubAgency.scoring("B", 700).withDelay(200),
                StubAgency.scoring("C", 700).withDelay(200));
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        AtomicInteger approved = new AtomicInteger();

        try (VirtualThreadScoringEngine engine = new VirtualThreadScoringEngine(agencies)) {
            int platformBefore = threads.getThreadCount();
            threads.resetPeakThreadCount();
            long start = System.nanoTime();
            try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
                for (int i = 0; i < 10_000; i++) {
                    clients.submit(() -> {
                        if (engine.evaluateRequest(TestRequests.valid()).approved()) {
                            approved.incrementAndGet();
                        }
                    });
                }
            }
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;

            assertEquals(10_000, approved.get());
            // 30 000 блокуючих викликів по 200 мс: послідовно це 6 000 с, на віртуальних потоках — кілька секунд.
            assertTrue(elapsedMs < 10_000, "took " + elapsedMs + " ms");
            int extraPlatformThreads = threads.getPeakThreadCount() - platformBefore;
            assertTrue(extraPlatformThreads <= Runtime.getRuntime().availableProcessors() * 2 + 4,
                    "platform threads grew by " + extraPlatformThreads);
        }
    }
}
