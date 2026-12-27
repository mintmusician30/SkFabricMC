package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.item.BoneMealItem. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.item.BoneMealItem.class)
public abstract class BoneMealFertilizeMixin {
    @Inject(method = "growCrop", at = @At("HEAD"), cancellable = true, require = 0)
    private static void skfabric$growCrop34(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, CallbackInfoReturnable<Boolean> ci) {
        if (McExtra.blockEvent("fertilize", level, pos)) ci.setReturnValue(false);
    }
}
