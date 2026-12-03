package net.levelsfr.createadvancedoptimization.diagnostics.profiler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportComparisonTest {

    @TempDir
    Path reports;

    @Test
    void ignoresPartialExportsAndComparesDistinctSessionsPerTick() throws IOException {
        createReport("01-baseline.json", "a", 200, 200.0, 50, "server-tick-exclusive-v1");
        createReport("02-newer-export01.json", "b", 400, 200.0, 50, "server-tick-exclusive-v1");
        createReport("02-newer-export02.json", "b", 400, 200.0, 50, "server-tick-exclusive-v1");
        Files.writeString(reports.resolve("03-broken.json"), "{");

        var comparison = ReportWriter.compareLatestReports(reports);
        assertEquals("02-newer-export02.json", comparison.newerReport().getFileName().toString());
        assertEquals("01-baseline.json", comparison.olderReport().getFileName().toString());
        assertTrue(comparison.comparableTimings());
        assertFalse(comparison.comparableSpikes());
        assertEquals(0.5, comparison.newerProfiledMsPerTick());
        assertEquals(1.0, comparison.olderProfiledMsPerTick());
    }

    @Test
    void refusesTimingDeltasFromOlderReportsAndIncompatibleThresholds() throws IOException {
        createReport("01.json", "a", 200, 500.0, 75, "legacy");
        assertNull(ReportWriter.compareLatestReports(reports));
        createReport("02.json", "b", 200, 200.0, 50, "server-tick-exclusive-v1");
        var comparison = ReportWriter.compareLatestReports(reports);
        assertFalse(comparison.comparableTimings());
        assertFalse(comparison.comparableSpikes());
    }

    private void createReport(String file, String session, int ticks, double ms, int threshold, String timing) throws IOException {
        Files.writeString(reports.resolve(file), """
            {"sessionId": "%s", "tickSamples": %d, "profiledCreateTimeMs": %s,
             "lagSpikeThresholdMs": %d, "averageMspt": 40, "timingModel": "%s"}
            """.formatted(session, ticks, ms, threshold, timing));
    }
}
