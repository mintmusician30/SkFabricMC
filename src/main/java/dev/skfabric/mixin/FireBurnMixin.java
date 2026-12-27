package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.level.block.FireBlock. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.level.block.FireBlock.class)
public abstract class FireBurnMixin {
    @Inject(method = "checkBurnOut", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$checkBurnOut978(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int chance, net.minecraft.util.RandomSource random, int age, CallbackInfo ci) {
        net.minecraft.world.level.block.FireBlock self = (net.minecraft.world.level.block.FireBlock) (Object) this;
        if (McExtra.blockEvent("block burn", level, pos)) ci.cancel();
    }
}
