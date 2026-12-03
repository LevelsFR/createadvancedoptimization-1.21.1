package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.processing.basin.BasinOperatingBlockEntity;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import java.util.List;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BasinOperatingBlockEntity.class)
public abstract class BasinOperatingBlockEntityMixin {

    @WrapMethod(method = "getMatchingRecipes")
    private List<Recipe<?>> cao$profile(Operation<List<Recipe<?>>> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.BASIN_MATCH_RECIPES);
        try {
            return original.call();
        } finally {
            CreateProfilerManager.end(ProfiledSection.BASIN_MATCH_RECIPES, scope);
        }
    }
}
