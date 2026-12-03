package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.logistics.packagerLink.GlobalLogisticsManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GlobalLogisticsManager.class)
public abstract class GlobalLogisticsManagerMixin {

    @WrapMethod(method = "tick")
    private void cao$profile(Level level, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.GLOBAL_LOGISTICS_TICK);
        try {
            original.call(level);
        } finally {
            CreateProfilerManager.end(ProfiledSection.GLOBAL_LOGISTICS_TICK, scope);
        }
    }
}
