package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class SimulatedCreditAgencyTest {

    private static final LatencyProfile INSTANT =
            new LatencyProfile(Duration.ZERO, Duration.ofMillis(1), Duration.ofMillis(100));

    @Test
    void generatesScoresWithinRange() throws Exception {
        SimulatedCreditAgency agency = new SimulatedCreditAgency("Bureau", INSTANT, 0.0, 0.0);
        for (int i = 0; i < 300; i++) {
            RiskScore score = agency.assess(TestRequests.valid());
            assertEquals("Bureau", score.agencyName());
            assertTrue(score.score() >= 300 && score.score() <= 850, "score " + score.score());
        }
    }

    @Test
    void blacklistRateOfOneAlwaysBlacklists() throws Exception {
        SimulatedCreditAgency agency = new SimulatedCreditAgency("Registry", INSTANT, 0.0, 1.0);
        assertTrue(agency.assess(TestRequests.valid()).isBlacklisted());
    }

    @Test
    void failureRateOfOneAlwaysFailsWithIoException() {
        SimulatedCreditAgency agency = new SimulatedCreditAgency("Bureau", INSTANT, 1.0, 0.0);
        for (int i = 0; i < 10; i++) {
            assertThrows(IOException.class, () -> agency.assess(TestRequests.valid()));
        }
    }

    @Test
    @Timeout(5)
    void slowResponseTimesOutAtReadTimeout() {
        LatencyProfile slow = new LatencyProfile(Duration.ofSeconds(30), Duration.ofSeconds(30), Duration.ofMillis(100));
        SimulatedCreditAgency agency = new SimulatedCreditAgency("Bureau", slow, 0.0, 0.0);
        long start = System.nanoTime();
        assertThrows(SocketTimeoutException.class, () -> agency.assess(TestRequests.valid()));
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs >= 100 && elapsedMs < 3_000, "elapsed " + elapsedMs);
    }

    @Test
    void rejectsInvalidSettings() {
        assertThrows(IllegalArgumentException.class, () -> new SimulatedCreditAgency("", INSTANT, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new SimulatedCreditAgency("A", INSTANT, 1.5, 0));
        assertThrows(IllegalArgumentException.class, () -> new SimulatedCreditAgency("A", INSTANT, 0, Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new LatencyProfile(Duration.ofMillis(700), Duration.ofMillis(300), Duration.ofSeconds(1)));
    }
}
