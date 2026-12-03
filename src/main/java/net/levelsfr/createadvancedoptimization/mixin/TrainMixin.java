package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.entity.Train;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Train.class)
public abstract class TrainMixin {

    @WrapMethod(method = "earlyTick")
    private void cao$profileEarlyTick(Level level, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.TRAIN_EARLY_TICK);
        try {
            original.call(level);
        } finally {
            CreateProfilerManager.end(ProfiledSection.TRAIN_EARLY_TICK, scope);
        }
    }

    @WrapMethod(method = "tick")
    private void cao$profileTick(Level level, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.TRAIN_TICK);
        try {
            original.call(level);
        } finally {
            CreateProfilerManager.end(ProfiledSection.TRAIN_TICK, scope);
        }
    }
}
