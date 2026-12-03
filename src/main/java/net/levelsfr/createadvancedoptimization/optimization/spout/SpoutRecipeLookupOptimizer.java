package net.levelsfr.createadvancedoptimization.optimization.spout;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.fluids.spout.FillingBySpout;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.fluids.transfer.GenericItemFilling;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.OptimizationStats;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

public final class SpoutRecipeLookupOptimizer {

    private static volatile RecipeContext recipeContext;

    private SpoutRecipeLookupOptimizer() {
    }

    public static boolean canItemBeFilled(Object spout, Level level, ItemStack stack) {
        int scope = CreateProfilerManager.begin(ProfiledSection.FILLING_CAN_ITEM_BE_FILLED);
        try {
            RecipeContext context = contextFor(level, stack);
            if (context == null || !context.cacheable()) {
                return FillingBySpout.canItemBeFilled(level, stack);
            }

            SingleRecipeInput input = new SingleRecipeInput(stack);
            // This lookup installs the assembly recipe's next-result supplier.
            return SequencedAssemblyRecipe.getRecipe(level, input, AllRecipeTypes.FILLING.getType(), FillingRecipe.class).isPresent()
                || lookup(spout, level, input, context).firstMatch() != null
                || GenericItemFilling.canItemBeFilled(level, stack);
        } finally {
            CreateProfilerManager.end(ProfiledSection.FILLING_CAN_ITEM_BE_FILLED, scope);
        }
    }

    public static int getRequiredAmountForItem(Object spout, Level level, ItemStack stack, FluidStack fluidStack) {
        int scope = CreateProfilerManager.begin(ProfiledSection.FILLING_GET_REQUIRED_AMOUNT);
        try {
            RecipeContext context = contextFor(level, stack);
            if (context == null || !context.cacheable()) {
                return FillingBySpout.getRequiredAmountForItem(level, stack, fluidStack);
            }

            SingleRecipeInput input = new SingleRecipeInput(stack);
            Optional<RecipeHolder<FillingRecipe>> assembly = SequencedAssemblyRecipe.getRecipe(
                level, input, AllRecipeTypes.FILLING.getType(), FillingRecipe.class,
                recipe -> recipe.value().matches(input, level) && recipe.value().getRequiredFluid().test(fluidStack));
            if (assembly.isPresent()) {
                SizedFluidIngredient required = assembly.get().value().getRequiredFluid();
                if (required.ingredient().test(fluidStack)) {
                    return required.amount();
                }
            }

            SpoutRecipeLookupResult match = lookup(spout, level, input, context);
            if (match.multipleMatches()) {
                for (RecipeHolder<Recipe<SingleRecipeInput>> holder : context.manager().getRecipesFor(AllRecipeTypes.FILLING.getType(), input, level)) {
                    SizedFluidIngredient required = ((FillingRecipe) holder.value()).getRequiredFluid();
                    if (required.ingredient().test(fluidStack)) {
                        return required.amount();
                    }
                }
            } else if (match.firstMatch() != null) {
                SizedFluidIngredient required = match.firstMatch().getRequiredFluid();
                if (required.ingredient().test(fluidStack)) {
                    return required.amount();
                }
            }
            return GenericItemFilling.getRequiredAmountForItem(level, stack, fluidStack);
        } finally {
            CreateProfilerManager.end(ProfiledSection.FILLING_GET_REQUIRED_AMOUNT, scope);
        }
    }

    public static void invalidate() {
        recipeContext = null;
    }

    private static RecipeContext contextFor(Level level, ItemStack stack) {
        if (!(level instanceof ServerLevel serverLevel) || !serverLevel.getServer().isSameThread()
            || !CAOServerConfig.spoutRecipeCacheEnabled() || stack.isEmpty()) {
            return null;
        }

        RecipeManager manager = level.getRecipeManager();
        RecipeContext context = recipeContext;
        if (context == null || context.manager() != manager) {
            List<RecipeHolder<Recipe<SingleRecipeInput>>> recipes = manager.getAllRecipesFor(AllRecipeTypes.FILLING.getType());
            boolean cacheable = recipes.stream().allMatch(holder -> {
                Recipe<?> recipe = holder.value();
                return recipe.getClass() == FillingRecipe.class && !recipe.getIngredients().isEmpty()
                    && !recipe.getIngredients().getFirst().isCustom();
            });
            context = new RecipeContext(manager, recipes, cacheable);
            recipeContext = context;
        }
        return context;
    }

    private static SpoutRecipeLookupResult lookup(Object spout, Level level, SingleRecipeInput input, RecipeContext context) {
        Map<Item, SpoutRecipeLookupResult> cache = ((SpoutRecipeCacheHolder) spout).cao$getSpoutRecipeCache(context);
        Item item = input.item().getItem();
        OptimizationStats.recordSpoutLookup();
        SpoutRecipeLookupResult match = cache.get(item);
        if (match == null) {
            OptimizationStats.recordSpoutMiss();
            match = findRegularMatches(level, input, context.recipes());
            cache.put(item, match);
        } else {
            OptimizationStats.recordSpoutHit();
        }
        if (match.firstMatch() == null) {
            OptimizationStats.recordSpoutNegativeResult();
        }
        return match;
    }

    private static SpoutRecipeLookupResult findRegularMatches(Level level, SingleRecipeInput input,
                                                               List<RecipeHolder<Recipe<SingleRecipeInput>>> recipes) {
        FillingRecipe first = null;
        for (RecipeHolder<Recipe<SingleRecipeInput>> holder : recipes) {
            FillingRecipe recipe = (FillingRecipe) holder.value();
            if (recipe.matches(input, level)) {
                if (first != null) {
                    return new SpoutRecipeLookupResult(first, true);
                }
                first = recipe;
            }
        }
        return new SpoutRecipeLookupResult(first, false);
    }

    private record RecipeContext(RecipeManager manager, List<RecipeHolder<Recipe<SingleRecipeInput>>> recipes, boolean cacheable) {
    }
}
