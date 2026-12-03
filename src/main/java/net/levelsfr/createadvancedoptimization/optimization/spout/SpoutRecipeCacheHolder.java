package net.levelsfr.createadvancedoptimization.optimization.spout;

import java.util.Map;
import net.minecraft.world.item.Item;

public interface SpoutRecipeCacheHolder {

    Map<Item, SpoutRecipeLookupResult> cao$getSpoutRecipeCache(Object recipeContext);
}
