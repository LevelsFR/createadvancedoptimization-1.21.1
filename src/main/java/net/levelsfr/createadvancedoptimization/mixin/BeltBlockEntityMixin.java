package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import java.util.Map;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BeltBlockEntity.class)
public abstract class BeltBlockEntityMixin {

    @Shadow
    public Map<Entity, ?> passengers;

    @Shadow
    public abstract boolean isController();

    @WrapMethod(method = "tick")
    private void cao$profile(Operation<Void> original) {
        if (!CreateProfilerManager.isProfilingEnabled()) {
            original.call();
            return;
        }
        ProfiledSection section = isController()
            ? ProfiledSection.BELT_CONTROLLER_TICK : ProfiledSection.BELT_SEGMENT_TICK;
        int scope = CreateProfilerManager.begin(section);
        try {
            original.call();
        } finally {
            CreateProfilerManager.end(section, scope);
        }
    }

    // The block entity cache avoids an equivalent world lookup per segment tick.
    @Redirect(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;")
    )
    private BlockState cao$reuseBlockEntityState(Level level, BlockPos pos) {
        BeltBlockEntity belt = (BeltBlockEntity) (Object) this;
        if (CAOServerConfig.beltTickFastPathsEnabled() && level instanceof ServerLevel
            && !belt.isVirtual() && !belt.isRemoved()) {
            return belt.getBlockState();
        }
        return level.getBlockState(pos);
    }

    // Item transport has already run here; an empty passenger map has no remaining work.
    @Inject(
        method = "tick",
        at = @At(value = "NEW", target = "java/util/ArrayList", ordinal = 0),
        cancellable = true
    )
    private void cao$skipEmptyPassengerCleanup(CallbackInfo ci) {
        if (CAOServerConfig.beltTickFastPathsEnabled() && passengers != null && passengers.isEmpty()) {
            ci.cancel();
        }
    }
}
