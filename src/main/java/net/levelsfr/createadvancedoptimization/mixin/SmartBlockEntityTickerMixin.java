package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(SmartBlockEntityTicker.class)
public abstract class SmartBlockEntityTickerMixin {

    @WrapMethod(method = "tick")
    private void cao$profile(Level level, BlockPos pos, BlockState state, BlockEntity entity, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.SMART_BLOCK_ENTITY_TICKER_TICK);
        try {
            original.call(level, pos, state, entity);
        } finally {
            CreateProfilerManager.end(ProfiledSection.SMART_BLOCK_ENTITY_TICKER_TICK, scope);
        }
    }
}
