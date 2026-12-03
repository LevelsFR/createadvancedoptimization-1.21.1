package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(RecipeGridHandler.class)
public abstract class RecipeGridHandlerMixin {

    @WrapMethod(method = "tryToApplyRecipe")
    private static ItemStack cao$profile(Level level, RecipeGridHandler.GroupedItems items, Operation<ItemStack> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.CRAFTER_APPLY_RECIPE);
        try {
            return original.call(level, items);
        } finally {
            CreateProfilerManager.end(ProfiledSection.CRAFTER_APPLY_RECIPE, scope);
        }
    }
}
