package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.level.block.SpreadingSnowyBlock. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.level.block.SpreadingSnowyBlock.class)
public abstract class GrassSpreadMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$randomTick764(net.minecraft.world.level.block.state.BlockState state, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.util.RandomSource random, CallbackInfo ci) {
        net.minecraft.world.level.block.SpreadingSnowyBlock self = (net.minecraft.world.level.block.SpreadingSnowyBlock) (Object) this;
        if (McExtra.blockEvent("block spread", level, pos)) ci.cancel();
    }
}
