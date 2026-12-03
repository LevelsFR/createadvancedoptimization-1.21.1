package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.kinetics.belt.transport.BeltInventory;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import java.util.List;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BeltInventory.class)
public abstract class BeltInventoryMixin {

    @Shadow
    @Final
    private List<TransportedItemStack> items;

    @Shadow
    @Final
    private List<TransportedItemStack> toInsert;

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"), cancellable = true)
    private void cao$skipEmptyItemTraversal(CallbackInfo ci) {
        // Create has already applied pending transfers and processed direction changes.
        if (CAOServerConfig.beltTickFastPathsEnabled() && items.isEmpty()) {
            ci.cancel();
        }
    }

    @WrapMethod(method = "tick")
    private void cao$profile(Operation<Void> original) {
        if (!CreateProfilerManager.isProfilingEnabled()) {
            original.call();
            return;
        }
        ProfiledSection section = items.isEmpty() && toInsert.isEmpty()
            ? ProfiledSection.BELT_INVENTORY_EMPTY_TICK : ProfiledSection.BELT_INVENTORY_ACTIVE_TICK;
        int scope = CreateProfilerManager.begin(section);
        try {
            original.call();
        } finally {
            CreateProfilerManager.end(section, scope);
        }
    }
}
