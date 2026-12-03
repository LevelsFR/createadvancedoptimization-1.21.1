package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.fluids.spout.SpoutBlockEntity;
import com.simibubi.create.content.kinetics.belt.behaviour.BeltProcessingBehaviour;
import com.simibubi.create.content.kinetics.belt.behaviour.TransportedItemStackHandlerBehaviour;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import java.util.Map;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.OptimizationStats;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.levelsfr.createadvancedoptimization.optimization.spout.SpoutRecipeCacheHolder;
import net.levelsfr.createadvancedoptimization.optimization.spout.SpoutRecipeLookupOptimizer;
import net.levelsfr.createadvancedoptimization.optimization.spout.SpoutRecipeLookupResult;
import net.levelsfr.createadvancedoptimization.util.BoundedLruMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(SpoutBlockEntity.class)
public abstract class SpoutBlockEntityMixin implements SpoutRecipeCacheHolder {

    @Unique
    private Map<Item, SpoutRecipeLookupResult> cao$spoutRecipeCache;

    @Unique
    private int cao$cacheCapacity = -1;

    @Unique
    private Object cao$recipeContext;

    @Override
    public Map<Item, SpoutRecipeLookupResult> cao$getSpoutRecipeCache(Object recipeContext) {
        int capacity = CAOServerConfig.SPOUT_RECIPE_CACHE_MAX_ENTRIES.get();
        if (cao$spoutRecipeCache == null || capacity != cao$cacheCapacity) {
            cao$spoutRecipeCache = new BoundedLruMap<>(capacity, ignored -> OptimizationStats.recordSpoutEviction());
            cao$cacheCapacity = capacity;
        } else if (recipeContext != cao$recipeContext) {
            cao$spoutRecipeCache.clear();
        }
        cao$recipeContext = recipeContext;
        return cao$spoutRecipeCache;
    }

    @WrapMethod(method = "onItemReceived")
    private BeltProcessingBehaviour.ProcessingResult cao$profileReceived(TransportedItemStack stack, TransportedItemStackHandlerBehaviour handler, Operation<BeltProcessingBehaviour.ProcessingResult> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.SPOUT_ON_ITEM_RECEIVED);
        try {
            return original.call(stack, handler);
        } finally {
            CreateProfilerManager.end(ProfiledSection.SPOUT_ON_ITEM_RECEIVED, scope);
        }
    }

    @WrapMethod(method = "whenItemHeld")
    private BeltProcessingBehaviour.ProcessingResult cao$profileHeld(TransportedItemStack stack, TransportedItemStackHandlerBehaviour handler, Operation<BeltProcessingBehaviour.ProcessingResult> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.SPOUT_WHEN_ITEM_HELD);
        try {
            return original.call(stack, handler);
        } finally {
            CreateProfilerManager.end(ProfiledSection.SPOUT_WHEN_ITEM_HELD, scope);
        }
    }

    @Redirect(method = "onItemReceived", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/spout/FillingBySpout;canItemBeFilled(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean cao$redirectCanItemBeFilledOnReceive(Level level, ItemStack stack) {
        return SpoutRecipeLookupOptimizer.canItemBeFilled((SpoutBlockEntity) (Object) this, level, stack);
    }

    @Redirect(method = "onItemReceived", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/spout/FillingBySpout;getRequiredAmountForItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/neoforged/neoforge/fluids/FluidStack;)I"))
    private int cao$redirectRequiredAmountOnReceive(Level level, ItemStack stack, FluidStack fluidStack) {
        return SpoutRecipeLookupOptimizer.getRequiredAmountForItem((SpoutBlockEntity) (Object) this, level, stack, fluidStack);
    }

    @Redirect(method = "whenItemHeld", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/spout/FillingBySpout;canItemBeFilled(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean cao$redirectCanItemBeFilledWhenHeld(Level level, ItemStack stack) {
        return SpoutRecipeLookupOptimizer.canItemBeFilled((SpoutBlockEntity) (Object) this, level, stack);
    }

    @Redirect(method = "whenItemHeld", at = @At(value = "INVOKE", target = "Lcom/simibubi/create/content/fluids/spout/FillingBySpout;getRequiredAmountForItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/neoforged/neoforge/fluids/FluidStack;)I"))
    private int cao$redirectRequiredAmountWhenHeld(Level level, ItemStack stack, FluidStack fluidStack) {
        return SpoutRecipeLookupOptimizer.getRequiredAmountForItem((SpoutBlockEntity) (Object) this, level, stack, fluidStack);
    }
}
