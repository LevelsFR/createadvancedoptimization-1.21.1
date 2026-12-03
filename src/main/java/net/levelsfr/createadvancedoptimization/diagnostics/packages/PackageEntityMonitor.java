package net.levelsfr.createadvancedoptimization.diagnostics.packages;

import com.simibubi.create.content.logistics.box.PackageEntity;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.levelsfr.createadvancedoptimization.CreateAdvancedOptimization;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.util.TopResults;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class PackageEntityMonitor {

    private static final PackageEntityMonitor INSTANCE = new PackageEntityMonitor();

    private final Map<ResourceKey<Level>, Integer> activeByDimension = new LinkedHashMap<>();
    private int activeTotal;
    private int peakActiveTotal;
    private long spawnedSinceReset;
    private boolean warningSent;
    private int lastWarningTick;

    private static final int STATIONARY_AGE_TICKS = 100;
    private static final double STATIONARY_SPEED_SQR = 0.000001D;

    private PackageEntityMonitor() {
    }

    public static PackageEntityMonitor getInstance() {
        return INSTANCE;
    }

    public synchronized void onEntityJoin(Entity entity, Level level, boolean loadedFromDisk) {
        if (!isEnabled() || !(entity instanceof PackageEntity) || !(level instanceof ServerLevel)) {
            return;
        }

        activeTotal++;
        activeByDimension.merge(level.dimension(), 1, Integer::sum);
        peakActiveTotal = Math.max(peakActiveTotal, activeTotal);
        if (!loadedFromDisk) {
            spawnedSinceReset++;
        }

        int tick = ((ServerLevel) level).getServer().getTickCount();
        if (activeTotal >= CAOServerConfig.PACKAGE_ENTITY_WARNING_THRESHOLD.get() && (!warningSent || tick - lastWarningTick >= 200)) {
            warningSent = true;
            lastWarningTick = tick;
            CreateAdvancedOptimization.LOGGER.warn("Active Create PackageEntity count reached {} on {}.", activeTotal, level.dimension().location());
        }
    }

    public synchronized void onEntityLeave(Entity entity, Level level) {
        if (!isEnabled() || !(entity instanceof PackageEntity) || !(level instanceof ServerLevel)) {
            return;
        }

        activeTotal = Math.max(0, activeTotal - 1);
        activeByDimension.compute(level.dimension(), (dimension, count) -> {
            if (count == null || count <= 1) {
                return null;
            }
            return count - 1;
        });
    }

    public synchronized int getActiveTotal() {
        return activeTotal;
    }

    public synchronized int getPeakActiveTotal() {
        return peakActiveTotal;
    }

    public synchronized long getSpawnedSinceReset() {
        return spawnedSinceReset;
    }

    public synchronized Map<ResourceKey<Level>, Integer> getActiveByDimension() {
        return new LinkedHashMap<>(activeByDimension);
    }

    public synchronized void reset(MinecraftServer server) {
        activeByDimension.clear();
        activeTotal = 0;
        peakActiveTotal = 0;
        spawnedSinceReset = 0L;
        warningSent = false;
        lastWarningTick = 0;
        if (server != null && isEnabled()) {
            rescan(server);
        }
    }

    public synchronized void rescan(MinecraftServer server) {
        PackageScan scan = scan(server, 0, 0, false);
        activeByDimension.clear();
        activeByDimension.putAll(scan.activeByDimension());
        activeTotal = scan.diagnostics().active();
        peakActiveTotal = Math.max(peakActiveTotal, activeTotal);
    }

    public List<ChunkPackageCount> collectTopChunks(MinecraftServer server, int limit) {
        return scan(server, limit, 0, false).topChunks();
    }

    public PackageDiagnostics collectDiagnostics(MinecraftServer server, int stalledLimit) {
        return scan(server, 0, stalledLimit, true).diagnostics();
    }

    public PackageScan collectReportSnapshot(MinecraftServer server, int limit) {
        return scan(server, limit, limit, true);
    }

    private static PackageScan scan(MinecraftServer server, int chunkLimit, int stalledLimit, boolean measureAge) {
        if (!isEnabled()) {
            return new PackageScan(Map.of(), List.of(), PackageDiagnostics.empty());
        }

        TopResults<ChunkPackageCount> topChunks = new TopResults<>(chunkLimit, CHUNKS_BY_COUNT);
        TopResults<PackageSnapshot> stalledPackages = new TopResults<>(stalledLimit, PACKAGES_BY_AGE);
        Map<ResourceKey<Level>, Integer> byDimension = new LinkedHashMap<>();
        int active = 0;
        long totalAgeTicks = 0L;
        int maxAgeTicks = 0;
        int stationaryCandidates = 0;
        int oldPackages = 0;

        for (ServerLevel level : server.getAllLevels()) {
            ResourceKey<Level> dimension = level.dimension();
            Long2IntOpenHashMap chunkCounts = chunkLimit > 0 ? new Long2IntOpenHashMap() : null;
            int inDimension = 0;
            for (Entity entity : level.getAllEntities()) {
                if (!(entity instanceof PackageEntity packageEntity)) {
                    continue;
                }

                inDimension++;
                if (chunkCounts != null) {
                    chunkCounts.addTo(packageEntity.chunkPosition().toLong(), 1);
                }
                if (!measureAge) {
                    continue;
                }

                int ageTicks = packageEntity.tickCount;
                totalAgeTicks += ageTicks;
                maxAgeTicks = Math.max(maxAgeTicks, ageTicks);
                if (ageTicks >= 20 * 60) {
                    oldPackages++;
                }

                Vec3 movement = packageEntity.getDeltaMovement();
                if (ageTicks >= STATIONARY_AGE_TICKS && movement.lengthSqr() <= STATIONARY_SPEED_SQR) {
                    stationaryCandidates++;
                    if (stalledLimit > 0) {
                        ChunkPos chunk = packageEntity.chunkPosition();
                        stalledPackages.add(new PackageSnapshot(dimension, packageEntity.getX(), packageEntity.getY(),
                            packageEntity.getZ(), chunk.x, chunk.z, ageTicks, packageEntity.insertionDelay, movement.length()));
                    }
                }
            }

            if (inDimension > 0) {
                byDimension.put(dimension, inDimension);
                active += inDimension;
            }
            if (chunkCounts != null) {
                for (Long2IntMap.Entry entry : chunkCounts.long2IntEntrySet()) {
                    long chunk = entry.getLongKey();
                    topChunks.add(new ChunkPackageCount(new ChunkKey(dimension, ChunkPos.getX(chunk), ChunkPos.getZ(chunk)), entry.getIntValue()));
                }
            }
        }

        double averageAgeTicks = active == 0 ? 0.0D : totalAgeTicks / (double) active;
        return new PackageScan(byDimension, topChunks.sorted(),
            new PackageDiagnostics(active, averageAgeTicks, maxAgeTicks, stationaryCandidates, oldPackages, stalledPackages.sorted()));
    }

    private static final Comparator<ChunkPackageCount> CHUNKS_BY_COUNT = Comparator
        .comparingInt(ChunkPackageCount::count).reversed()
        .thenComparing(count -> count.key().dimension().location())
        .thenComparingInt(count -> count.key().chunkX())
        .thenComparingInt(count -> count.key().chunkZ());

    private static final Comparator<PackageSnapshot> PACKAGES_BY_AGE = Comparator
        .comparingInt(PackageSnapshot::ageTicks).reversed()
        .thenComparing(snapshot -> snapshot.dimension().location())
        .thenComparingDouble(PackageSnapshot::x)
        .thenComparingDouble(PackageSnapshot::y)
        .thenComparingDouble(PackageSnapshot::z);

    public record PackageScan(Map<ResourceKey<Level>, Integer> activeByDimension,
                              List<ChunkPackageCount> topChunks, PackageDiagnostics diagnostics) {
    }

    public record ChunkPackageCount(ChunkKey key, int count) {
    }

    public record ChunkKey(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        public int minBlockX() {
            return chunkX << 4;
        }

        public int minBlockZ() {
            return chunkZ << 4;
        }

        public int maxBlockX() {
            return minBlockX() + 15;
        }

        public int maxBlockZ() {
            return minBlockZ() + 15;
        }
    }

    public record PackageDiagnostics(
        int active,
        double averageAgeTicks,
        int maxAgeTicks,
        int stationaryCandidates,
        int oldPackages,
        List<PackageSnapshot> stalledPackages
    ) {
        public double averageAgeSeconds() {
            return averageAgeTicks / 20.0D;
        }

        public double maxAgeSeconds() {
            return maxAgeTicks / 20.0D;
        }

        private static PackageDiagnostics empty() {
            return new PackageDiagnostics(0, 0.0D, 0, 0, 0, List.of());
        }
    }

    public record PackageSnapshot(
        ResourceKey<Level> dimension,
        double x,
        double y,
        double z,
        int chunkX,
        int chunkZ,
        int ageTicks,
        int insertionDelay,
        double speed
    ) {
        public double ageSeconds() {
            return ageTicks / 20.0D;
        }
    }

    private static boolean isEnabled() {
        return CAOServerConfig.diagnosticsEnabledFast();
    }
}
