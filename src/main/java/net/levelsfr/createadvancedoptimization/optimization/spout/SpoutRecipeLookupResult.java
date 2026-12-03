package net.levelsfr.createadvancedoptimization.optimization.spout;

import com.simibubi.create.content.fluids.transfer.FillingRecipe;

// A multiple-match lookup still uses Create's live recipe ordering for the amount.
public record SpoutRecipeLookupResult(FillingRecipe firstMatch, boolean multipleMatches) {
}
