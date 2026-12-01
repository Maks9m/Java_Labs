package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ScoringRulesTest {

    private static List<RiskScore> scores(int a, int b, int c) {
        return List.of(new RiskScore("A", a, false), new RiskScore("B", b, false), new RiskScore("C", c, false));
    }

    private static ScoringVerdict verdict(List<RiskScore> scores) {
        return ScoringRules.verdict(TestRequests.valid(), scores, System.nanoTime());
    }

    @Test
    void approvesWhenAverageReachesThreshold() {
        ScoringVerdict verdict = verdict(scores(600, 650, 700));
        assertEquals(650, verdict.finalScore());
        assertTrue(verdict.approved());
    }

    @Test
    void rejectsWhenAverageBelowThreshold() {
        ScoringVerdict verdict = verdict(scores(649, 649, 650));
        assertEquals(649, verdict.finalScore());
        assertFalse(verdict.approved());
    }

    @Test
    void usesIntegerAverage() {
        assertEquals(650, verdict(scores(650, 650, 651)).finalScore());
        assertEquals(649, verdict(scores(649, 650, 650)).finalScore());
    }

    @Test
    void anyBlacklistZeroesScoreAndRejects() {
        ScoringVerdict verdict = verdict(List.of(
                new RiskScore("A", 850, false),
                new RiskScore("B", 850, true),
                new RiskScore("C", 850, false)));
        assertEquals(0, verdict.finalScore());
        assertFalse(verdict.approved());
    }

    @Test
    void traceIdHasPrefixAndUuid() {
        ScoringVerdict verdict = verdict(scores(700, 700, 700));
        assertTrue(verdict.traceId().startsWith("TRACE-FIN-"));
        assertDoesNotThrow(() -> UUID.fromString(verdict.traceId().substring("TRACE-FIN-".length())));
    }

    @Test
    void verdictKeepsRequestAndMeasuresTime() {
        CreditRequest request = TestRequests.valid();
        long startedTwentyMsAgo = System.nanoTime() - 20_000_000L;
        ScoringVerdict verdict = ScoringRules.verdict(request, scores(700, 700, 700), startedTwentyMsAgo);
        assertSame(request, verdict.request());
        assertTrue(verdict.processingTimeMs() >= 20);
    }

    @Test
    void rejectsEmptyScores() {
        assertThrows(IllegalArgumentException.class, () -> verdict(List.of()));
    }

    @Test
    void riskScoreRejectsOutOfRangeScore() {
        assertThrows(IllegalArgumentException.class, () -> new RiskScore("A", 299, false));
        assertThrows(IllegalArgumentException.class, () -> new RiskScore("A", 851, false));
        assertThrows(IllegalArgumentException.class, () -> new RiskScore(" ", 500, false));
        assertDoesNotThrow(() -> new RiskScore("A", 300, false));
        assertDoesNotThrow(() -> new RiskScore("A", 850, false));
    }
}
