package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.contraptions.ContraptionHandler;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ContraptionHandler.class)
public abstract class ContraptionHandlerMixin {

    @WrapMethod(method = "tick")
    private static void cao$profile(Level level, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.CONTRAPTION_COLLISION_TICK);
        try {
            original.call(level);
        } finally {
            CreateProfilerManager.end(ProfiledSection.CONTRAPTION_COLLISION_TICK, scope);
        }
    }
}
