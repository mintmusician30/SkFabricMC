package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.level.block.IceBlock. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.level.block.IceBlock.class)
public abstract class IceFadeMixin {
    @Inject(method = "melt", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$melt256(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, CallbackInfo ci) {
        net.minecraft.world.level.block.IceBlock self = (net.minecraft.world.level.block.IceBlock) (Object) this;
        if (McExtra.blockEvent("block fade", level, pos)) ci.cancel();
    }
}
