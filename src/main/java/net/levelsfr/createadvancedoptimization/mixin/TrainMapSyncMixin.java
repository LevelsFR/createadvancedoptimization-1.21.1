package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.compat.trainmap.TrainMapSync;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TrainMapSync.class)
public abstract class TrainMapSyncMixin {

    @WrapMethod(method = "serverTick")
    private static void cao$profile(ServerTickEvent event, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.TRAIN_MAP_SYNC_TICK);
        try {
            original.call(event);
        } finally {
            CreateProfilerManager.end(ProfiledSection.TRAIN_MAP_SYNC_TICK, scope);
        }
    }
}
