package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.level.block.SaplingBlock. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.level.block.SaplingBlock.class)
public abstract class SaplingGrowMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$randomTick972(net.minecraft.world.level.block.state.BlockState state, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.util.RandomSource random, CallbackInfo ci) {
        net.minecraft.world.level.block.SaplingBlock self = (net.minecraft.world.level.block.SaplingBlock) (Object) this;
        if (McExtra.blockEvent("block grow", level, pos)) ci.cancel();
    }
}
