package net.levelsfr.createadvancedoptimization.diagnostics.profiler;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.OptimizationStats;
import net.levelsfr.createadvancedoptimization.diagnostics.packages.PackageEntityMonitor;
import net.minecraft.server.MinecraftServer;

public final class CreateProfilerManager {

    private static volatile ProfileSession activeSession;
    private static ProfileSession lastCompletedSession;

    private CreateProfilerManager() {
    }

    public static int begin(ProfiledSection section) {
        ProfileSession session = activeSession;
        return canSample(session) ? session.timings.enter(System.nanoTime()) : 0;
    }

    public static void end(ProfiledSection section, int scope) {
        if (scope == 0) {
            return;
        }
        ProfileSession session = activeSession;
        if (session == null || !session.server.isSameThread() || session.tickStartNanos == 0L) {
            return;
        }
        session.timings.exit(scope, System.nanoTime(), session.methodStats.get(section));
    }

    public static boolean isProfilingEnabled() {
        return activeSession != null && CAOServerConfig.diagnosticsEnabledFast();
    }

    private static boolean canSample(ProfileSession session) {
        return session != null && session.server.isSameThread() && session.tickStartNanos != 0L;
    }

    public static StartResult start(MinecraftServer server, int durationSeconds, String initiatedBy) {
        if (!CAOServerConfig.GENERAL_ENABLED.get()) {
            return StartResult.MOD_DISABLED;
        }
        if (!CAOServerConfig.DIAGNOSTICS_ENABLED.get()) {
            return StartResult.DIAGNOSTICS_DISABLED;
        }
        if (durationSeconds < 5 || durationSeconds > 3600) {
            return StartResult.INVALID_DURATION;
        }
        if (activeSession != null) {
            return StartResult.ALREADY_ACTIVE;
        }
        activeSession = new ProfileSession(server, durationSeconds, initiatedBy);
        return StartResult.STARTED;
    }

    public static ProfileSession stop() {
        ProfileSession session = activeSession;
        if (session == null) {
            return null;
        }
        activeSession = null;
        session.finish();
        lastCompletedSession = session;
        return session;
    }

    public static void resetAll() {
        activeSession = null;
        lastCompletedSession = null;
    }

    public static boolean isActive() {
        return activeSession != null;
    }

    public static boolean shouldAutoStop(MinecraftServer server) {
        ProfileSession session = activeSession;
        return session != null && session.server == server && server.getTickCount() - session.startTick >= session.requestedDurationSeconds * 20;
    }

    public static void onServerTickStart(MinecraftServer server) {
        ProfileSession session = activeSession;
        if (session != null && session.server == server && isProfilingEnabled()) {
            session.tickStartNanos = System.nanoTime();
        }
    }

    public static void onServerTickEnd(MinecraftServer server) {
        ProfileSession session = activeSession;
        if (session == null || session.server != server || session.tickStartNanos == 0L) {
            return;
        }

        double mspt = (System.nanoTime() - session.tickStartNanos) / 1_000_000.0D;
        session.tickStartNanos = 0L;
        session.timings.reset();
        session.recordTick(mspt, server.getTickCount());
        session.recordPackageMetrics(PackageEntityMonitor.getInstance());
    }

    public static ProfileSession getActiveSession() {
        return activeSession;
    }

    public static ProfileSession getLastCompletedSession() {
        return lastCompletedSession;
    }

    public enum StartResult {
        STARTED,
        ALREADY_ACTIVE,
        DIAGNOSTICS_DISABLED,
        MOD_DISABLED,
        INVALID_DURATION
    }

    public static final class ProfileSession {

        private final Instant startedAt;
        private final MinecraftServer server;
        private final String sessionId;
        private final String initiatedBy;
        private final int requestedDurationSeconds;
        private final int startTick;
        private final int endTick;
        private final int thresholdMs;
        private final ProfileTimings timings = new ProfileTimings();
        private final Map<ProfiledSection, MethodStats> methodStats;
        private final OptimizationStats.Snapshot optimizationStatsAtStart;
        private final long spawnedPackagesAtStart;
        private long spawnedPackagesAtEnd;
        private OptimizationStats.Snapshot optimizationStatsAtEnd;
        private boolean finished;
        private int exportCount;
        private double totalMspt;
        private double maxMspt;
        private int maxMsptTick;
        private long tickSamples;
        private long ticksAboveThreshold;
        private long tickStartNanos;
        private int peakPackages;

        private ProfileSession(MinecraftServer server, int requestedDurationSeconds, String initiatedBy) {
            this.server = server;
            this.startedAt = Instant.now();
            this.sessionId = UUID.randomUUID().toString().substring(0, 8);
            this.initiatedBy = initiatedBy;
            this.requestedDurationSeconds = requestedDurationSeconds;
            this.startTick = server.getTickCount();
            this.endTick = this.startTick + requestedDurationSeconds * 20;
            this.thresholdMs = CAOServerConfig.LAG_SPIKE_THRESHOLD_MS.get();
            this.methodStats = new EnumMap<>(ProfiledSection.class);
            for (ProfiledSection section : ProfiledSection.values()) {
                methodStats.put(section, new MethodStats());
            }
            this.optimizationStatsAtStart = OptimizationStats.snapshot();
            PackageEntityMonitor packageMonitor = PackageEntityMonitor.getInstance();
            this.spawnedPackagesAtStart = packageMonitor.getSpawnedSinceReset();
            this.peakPackages = packageMonitor.getActiveTotal();
        }

        private void recordTick(double mspt, int tick) {
            totalMspt += mspt;
            boolean worstTick = mspt > maxMspt;
            if (worstTick) {
                maxMspt = mspt;
                maxMsptTick = tick;
            }
            tickSamples++;
            boolean spike = mspt >= thresholdMs;
            if (spike) {
                ticksAboveThreshold++;
            }
            for (MethodStats stats : methodStats.values()) {
                stats.endTick(spike, worstTick);
            }
        }

        private synchronized void recordPackageMetrics(PackageEntityMonitor monitor) {
            peakPackages = Math.max(peakPackages, monitor.getActiveTotal());
        }

        private void finish() {
            optimizationStatsAtEnd = OptimizationStats.snapshot();
            spawnedPackagesAtEnd = PackageEntityMonitor.getInstance().getSpawnedSinceReset();
            finished = true;
        }

        public Instant startedAt() {
            return startedAt;
        }

        public String sessionId() {
            return sessionId;
        }

        public String initiatedBy() {
            return initiatedBy;
        }

        public int requestedDurationSeconds() {
            return requestedDurationSeconds;
        }

        public int startTick() {
            return startTick;
        }

        public int endTick() {
            return endTick;
        }

        public boolean finished() {
            return finished;
        }

        public double averageMspt() {
            return tickSamples == 0 ? 0.0D : totalMspt / tickSamples;
        }

        public double maxMspt() {
            return maxMspt;
        }

        public int maxMsptTick() {
            return maxMsptTick;
        }

        public int thresholdMs() {
            return thresholdMs;
        }

        public long tickSamples() {
            return tickSamples;
        }

        public long ticksAboveThreshold() {
            return ticksAboveThreshold;
        }

        public synchronized int nextExportSequence() {
            exportCount++;
            return exportCount;
        }

        public List<Map.Entry<ProfiledSection, MethodStats>> sortedEntries() {
            List<Map.Entry<ProfiledSection, MethodStats>> entries = new ArrayList<>();
            methodStats.entrySet().stream().filter(entry -> entry.getValue().calls > 0).forEach(entries::add);
            entries.sort(Comparator.comparingLong((Map.Entry<ProfiledSection, MethodStats> entry) -> entry.getValue().totalNanos).reversed());
            return entries;
        }

        public OptimizationStats.Snapshot optimizationStatsDelta() {
            OptimizationStats.Snapshot end = optimizationStatsAtEnd == null ? OptimizationStats.snapshot() : optimizationStatsAtEnd;
            return OptimizationStats.delta(optimizationStatsAtStart, end);
        }

        public synchronized int peakPackages() {
            return peakPackages;
        }

        public long spawnedPackages(PackageEntityMonitor monitor) {
            long spawned = finished ? spawnedPackagesAtEnd : monitor.getSpawnedSinceReset();
            return Math.max(0L, spawned - spawnedPackagesAtStart);
        }
    }

    public static final class MethodStats {

        private long totalNanos;
        private long inclusiveNanos;
        private long calls;
        private long tickSelfNanos;
        private long tickInclusiveNanos;
        private long tickCalls;
        private long spikeSelfNanos;
        private long worstTickSelfNanos;

        void record(long elapsed, long self) {
            tickSelfNanos += self;
            tickInclusiveNanos += elapsed;
            tickCalls++;
        }

        void endTick(boolean spike, boolean worstTick) {
            totalNanos += tickSelfNanos;
            inclusiveNanos += tickInclusiveNanos;
            calls += tickCalls;
            if (spike) {
                spikeSelfNanos += tickSelfNanos;
            }
            if (worstTick) {
                worstTickSelfNanos = tickSelfNanos;
            }
            tickSelfNanos = 0;
            tickInclusiveNanos = 0;
            tickCalls = 0;
        }

        public double inclusiveMillis() {
            return inclusiveNanos / 1_000_000.0D;
        }

        public double spikeSelfMillis() {
            return spikeSelfNanos / 1_000_000.0D;
        }

        public double worstTickSelfMillis() {
            return worstTickSelfNanos / 1_000_000.0D;
        }

        public long totalNanos() {
            return totalNanos;
        }

        public long calls() {
            return calls;
        }

        public double totalMillis() {
            return totalNanos / 1_000_000.0D;
        }

        public double averageMicros() {
            return calls == 0 ? 0.0D : (totalNanos / 1_000.0D) / calls;
        }
    }
}
