package net.levelsfr.createadvancedoptimization.diagnostics.profiler;

import java.util.Arrays;

final class ProfileTimings {

    private long[] starts = new long[16];
    private long[] childNanos = new long[16];
    private int depth;

    int enter(long now) {
        if (depth == starts.length) {
            starts = Arrays.copyOf(starts, depth * 2);
            childNanos = Arrays.copyOf(childNanos, depth * 2);
        }
        starts[depth] = now;
        childNanos[depth] = 0;
        return ++depth;
    }

    void exit(int scope, long now, CreateProfilerManager.MethodStats stats) {
        if (scope != depth || depth == 0) {
            return;
        }
        int frame = --depth;
        long elapsed = now - starts[frame];
        stats.record(elapsed, elapsed - childNanos[frame]);
        if (frame > 0) {
            childNanos[frame - 1] += elapsed;
        }
    }

    void reset() {
        depth = 0;
    }
}
