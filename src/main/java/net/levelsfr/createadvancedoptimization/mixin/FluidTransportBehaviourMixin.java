package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(FluidTransportBehaviour.class)
public abstract class FluidTransportBehaviourMixin {

    @WrapMethod(method = "tick")
    private void cao$profile(Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.FLUID_TRANSPORT_TICK);
        try {
            original.call();
        } finally {
            CreateProfilerManager.end(ProfiledSection.FLUID_TRANSPORT_TICK, scope);
        }
    }
}
