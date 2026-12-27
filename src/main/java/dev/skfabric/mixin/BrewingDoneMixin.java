package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.level.block.entity.BrewingStandBlockEntity. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.level.block.entity.BrewingStandBlockEntity.class)
public abstract class BrewingDoneMixin {
    @Inject(method = "doBrew", at = @At("HEAD"), cancellable = true, require = 0)
    private static void skfabric$doBrew296(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.entity.BrewingStandBlockEntity self, CallbackInfo ci) {
        if (McExtra.blockEvent("brew", level, pos)) ci.cancel();
    }
}
