package net.levelsfr.createadvancedoptimization.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingInput;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {

    @Unique
    private Collection<RecipeHolder<?>> cao$fullCraftingList;
    @Unique
    private List<Collection<RecipeHolder<?>>> cao$craftingByDimensions;

    @ModifyExpressionValue(
        method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/RecipeManager;byType(Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/Collection;")
    )
    private Collection<RecipeHolder<?>> cao$skipImpossibleShapedRecipes(Collection<RecipeHolder<?>> all, RecipeType<?> type, RecipeInput input,
            Level level, RecipeHolder<?> lastRecipe) {
        if (type != RecipeType.CRAFTING || input.getClass() != MechanicalCraftingInput.class
            || !CAOServerConfig.generalEnabled() || !(level instanceof ServerLevel serverLevel)
            || !serverLevel.getServer().isSameThread() || !(all instanceof ImmutableList<?>)) {
            return all;
        }

        MechanicalCraftingInput grid = (MechanicalCraftingInput) input;
        int width = grid.width();
        int height = grid.height();
        if (width < 1 || width > 3 || height < 1 || height > 3) {
            return all;
        }

        // RecipeManager replaces this immutable list on reload or replaceRecipes, including without a sync event.
        if (all != cao$fullCraftingList) {
            cao$fullCraftingList = all;
            cao$craftingByDimensions = new ArrayList<>(Collections.nCopies(9, null));
        }
        int index = (height - 1) * 3 + width - 1;
        Collection<RecipeHolder<?>> candidates = cao$craftingByDimensions.get(index);
        if (candidates == null) {
            ImmutableList.Builder<RecipeHolder<?>> possible = ImmutableList.builder();
            for (RecipeHolder<?> holder : all) {
                Recipe<?> recipe = holder.value();
                if (recipe.getClass() == ShapedRecipe.class) {
                    ShapedRecipe shaped = (ShapedRecipe) recipe;
                    // This exact implementation rejects different dimensions before consulting ingredients.
                    if (shaped.getWidth() != width || shaped.getHeight() != height) {
                        continue;
                    }
                }
                possible.add(holder);
            }
            candidates = possible.build();
            cao$craftingByDimensions.set(index, candidates);
        }
        return candidates;
    }
}
