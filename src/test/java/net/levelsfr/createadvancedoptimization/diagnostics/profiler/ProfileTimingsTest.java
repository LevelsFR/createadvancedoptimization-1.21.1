package net.levelsfr.createadvancedoptimization.diagnostics.profiler;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProfileTimingsTest {

    @Test
    void nestedCallsContributeOnlyOnceAndWorstTickIsPreserved() {
        ProfileTimings timings = new ProfileTimings();
        var outer = new CreateProfilerManager.MethodStats();
        var inner = new CreateProfilerManager.MethodStats();
        int parent = timings.enter(100);
        int child = timings.enter(120);
        timings.exit(child, 160, inner);
        timings.exit(parent, 200, outer);
        outer.endTick(true, true);
        inner.endTick(true, true);

        timings.exit(timings.enter(300), 310, outer);
        outer.endTick(false, false);

        assertEquals(70, outer.totalNanos());
        assertEquals(40, inner.totalNanos());
        assertEquals(0.000110, outer.inclusiveMillis(), 0.000000001);
        assertEquals(0.000060, outer.spikeSelfMillis(), 0.000000001);
        assertEquals(0.000040, inner.worstTickSelfMillis(), 0.000000001);
        assertEquals(2, outer.calls());
    }

    @Test
    void reentrantSectionsAndDeepNestingKeepAccurateCounts() {
        ProfileTimings timings = new ProfileTimings();
        var stats = new CreateProfilerManager.MethodStats();
        for (int depth = 0; depth < 40; depth++) {
            assertEquals(depth + 1, timings.enter(depth));
        }
        for (int depth = 40; depth > 0; depth--) {
            timings.exit(depth, 80 - depth, stats);
        }
        assertEquals(0, stats.calls());
        stats.endTick(false, true);
        assertEquals(79, stats.totalNanos());
        assertEquals(40, stats.calls());
        timings.enter(100);
        timings.reset();
        assertEquals(1, timings.enter(200));
    }
}
