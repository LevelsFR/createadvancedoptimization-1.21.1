package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractContraptionEntity.class)
public abstract class AbstractContraptionEntityMixin {

    @WrapMethod(method = "tick")
    private void cao$profile(Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.CONTRAPTION_ENTITY_TICK);
        try {
            original.call();
        } finally {
            CreateProfilerManager.end(ProfiledSection.CONTRAPTION_ENTITY_TICK, scope);
        }
    }
}
