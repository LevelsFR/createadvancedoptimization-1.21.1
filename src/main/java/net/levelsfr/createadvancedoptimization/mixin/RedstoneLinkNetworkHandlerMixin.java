package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RedstoneLinkNetworkHandler.class)
public abstract class RedstoneLinkNetworkHandlerMixin {

    @WrapMethod(method = "updateNetworkOf")
    private void cao$profile(LevelAccessor level, IRedstoneLinkable link, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.REDSTONE_LINK_UPDATE);
        try {
            original.call(level, link);
        } finally {
            CreateProfilerManager.end(ProfiledSection.REDSTONE_LINK_UPDATE, scope);
        }
    }
}
