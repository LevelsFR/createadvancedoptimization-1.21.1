package net.levelsfr.createadvancedoptimization.event;

import com.simibubi.create.content.logistics.box.PackageEntity;
import net.levelsfr.createadvancedoptimization.command.CAOCommands;
import net.levelsfr.createadvancedoptimization.compatibility.CreateCompatibility;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.OptimizationStats;
import net.levelsfr.createadvancedoptimization.diagnostics.packages.PackageEntityMonitor;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.optimization.spout.SpoutRecipeLookupOptimizer;
import net.levelsfr.createadvancedoptimization.util.SignatureUtil;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class ServerEvents {

    private boolean packageTrackingEnabled;

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        CAOCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        CAOServerConfig.refreshCachedState();
        CreateCompatibility.validateOrThrow();
        SignatureUtil.invalidateRecipeCaches();
        OptimizationStats.reset();
        PackageEntityMonitor.getInstance().reset(event.getServer());
        packageTrackingEnabled = CAOServerConfig.diagnosticsEnabledFast();
        CreateProfilerManager.resetAll();
    }

    @SubscribeEvent
    public void onServerStopped(ServerStoppedEvent event) {
        SpoutRecipeLookupOptimizer.invalidate();
        OptimizationStats.reset();
        PackageEntityMonitor.getInstance().reset(null);
        CreateProfilerManager.resetAll();
    }

    @SubscribeEvent
    public void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            SignatureUtil.invalidateRecipeCaches();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onServerTickPre(ServerTickEvent.Pre event) {
        CreateProfilerManager.onServerTickStart(event.getServer());
        boolean enabled = CAOServerConfig.diagnosticsEnabledFast();
        if (enabled && !packageTrackingEnabled) {
            PackageEntityMonitor.getInstance().rescan(event.getServer());
        }
        packageTrackingEnabled = enabled;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onServerTickPost(ServerTickEvent.Post event) {
        CreateProfilerManager.onServerTickEnd(event.getServer());
        if (CreateProfilerManager.shouldAutoStop(event.getServer())) {
            CreateProfilerManager.ProfileSession session = CreateProfilerManager.stop();
            if (session != null) {
                CAOCommands.exportCompletedSession(event.getServer(), session);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof PackageEntity) {
            PackageEntityMonitor.getInstance().onEntityJoin(event.getEntity(), event.getLevel(), event.loadedFromDisk());
        }
    }

    @SubscribeEvent
    public void onEntityLeave(EntityLeaveLevelEvent event) {
        if (event.getEntity() instanceof PackageEntity) {
            PackageEntityMonitor.getInstance().onEntityLeave(event.getEntity(), event.getLevel());
        }
    }
}
