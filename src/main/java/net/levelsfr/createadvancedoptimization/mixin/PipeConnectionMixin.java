package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.fluids.PipeConnection;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(PipeConnection.class)
public abstract class PipeConnectionMixin {

    @WrapMethod(method = "manageSource")
    private void cao$profileSource(Level level, BlockPos pos, BlockEntity entity, Operation<Void> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.PIPE_CONNECTION_MANAGE_SOURCE);
        try {
            original.call(level, pos, entity);
        } finally {
            CreateProfilerManager.end(ProfiledSection.PIPE_CONNECTION_MANAGE_SOURCE, scope);
        }
    }

    @WrapMethod(method = "manageFlows")
    private boolean cao$profileFlows(Level level, BlockPos pos, FluidStack fluid, Predicate<FluidStack> extract, Operation<Boolean> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.PIPE_CONNECTION_MANAGE_FLOWS);
        try {
            return original.call(level, pos, fluid, extract);
        } finally {
            CreateProfilerManager.end(ProfiledSection.PIPE_CONNECTION_MANAGE_FLOWS, scope);
        }
    }
}
