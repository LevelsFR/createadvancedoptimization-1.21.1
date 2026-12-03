package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.trains.GlobalRailwayManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GlobalRailwayManager.class)
public abstract class GlobalRailwayManagerMixin {

    @WrapMethod(method = "tick")
    private void cao$profile(Level level, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.GLOBAL_RAILWAY_TICK);
        try {
            original.call(level);
        } finally {
            CreateProfilerManager.end(ProfiledSection.GLOBAL_RAILWAY_TICK, scope);
        }
    }
}
