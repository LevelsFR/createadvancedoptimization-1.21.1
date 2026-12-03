package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.InvManipulationBehaviour;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import com.simibubi.create.foundation.item.ItemHelper.ExtractionCountMode;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(InvManipulationBehaviour.class)
public abstract class InvManipulationBehaviourMixin {

    @WrapMethod(method = "extract(Lcom/simibubi/create/foundation/item/ItemHelper$ExtractionCountMode;ILjava/util/function/Predicate;)Lnet/minecraft/world/item/ItemStack;")
    private ItemStack cao$profile(ExtractionCountMode mode, int amount, Predicate<ItemStack> filter, Operation<ItemStack> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.INV_MANIPULATION_EXTRACT);
        try {
            return original.call(mode, amount, filter);
        } finally {
            CreateProfilerManager.end(ProfiledSection.INV_MANIPULATION_EXTRACT, scope);
        }
    }
}
