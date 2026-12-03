package net.levelsfr.createadvancedoptimization.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.equipment.armor.DivingBootsItem;
import net.levelsfr.createadvancedoptimization.config.CAOServerConfig;
import net.levelsfr.createadvancedoptimization.diagnostics.OptimizationStats;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.CreateProfilerManager;
import net.levelsfr.createadvancedoptimization.diagnostics.profiler.ProfiledSection;
import net.levelsfr.createadvancedoptimization.mixin.accessor.EntityPersistentDataAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(DivingBootsItem.class)
public abstract class DivingBootsItemMixin {

    @Unique
    private static final CompoundTag cao$EMPTY_PERSISTENT_DATA = new CompoundTag();

    @WrapMethod(method = "affects")
    private static boolean cao$profile(LivingEntity entity, Operation<Boolean> original) {
        int scope = CreateProfilerManager.begin(ProfiledSection.DIVING_BOOTS);
        try {
            return original.call(entity);
        } finally {
            CreateProfilerManager.end(ProfiledSection.DIVING_BOOTS, scope);
        }
    }

    @Redirect(method = "affects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getPersistentData()Lnet/minecraft/nbt/CompoundTag;", ordinal = 0))
    private static CompoundTag cao$avoidCreatingEmptyPersistentData(LivingEntity entity) {
        if (!CAOServerConfig.divingBootsEnabled()) {
            return entity.getPersistentData();
        }

        CompoundTag persistentData = ((EntityPersistentDataAccessor) entity).cao$getPersistentData();
        return persistentData == null ? cao$EMPTY_PERSISTENT_DATA : persistentData;
    }

    @Redirect(method = "affects", at = @At(value = "INVOKE", target = "Lnet/minecraft/nbt/CompoundTag;remove(Ljava/lang/String;)V"))
    private static void cao$skipRedundantHeavyBootsRemoval(CompoundTag tag, String key) {
        if (tag != cao$EMPTY_PERSISTENT_DATA) {
            tag.remove(key);
            return;
        }

        OptimizationStats.recordDivingBootsMarkerRemovalSkipped();
    }

}
