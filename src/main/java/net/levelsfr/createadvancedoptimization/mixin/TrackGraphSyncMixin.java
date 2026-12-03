package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.graph.TrackGraphSync;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TrackGraphSync.class)
public abstract class TrackGraphSyncMixin {

    @WrapMethod(method = "serverTick")
    private void cao$profile(Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.TRACK_GRAPH_SYNC_TICK);
        try {
            original.call();
        } finally {
            CreateProfilerManager.end(ProfiledSection.TRACK_GRAPH_SYNC_TICK, scope);
        }
    }
}
