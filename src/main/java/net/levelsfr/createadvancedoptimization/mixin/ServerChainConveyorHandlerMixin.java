package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.kinetics.chainConveyor.ServerChainConveyorHandler;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerChainConveyorHandler.class)
public abstract class ServerChainConveyorHandlerMixin {

    @WrapMethod(method = "tick")
    private static void cao$profile(Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.CHAIN_CONVEYOR_TICK);
        try {
            original.call();
        } finally {
            CreateProfilerManager.end(ProfiledSection.CHAIN_CONVEYOR_TICK, scope);
        }
    }
}
