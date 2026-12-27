package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.level.material.FlowingFluid. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.level.material.FlowingFluid.class)
public abstract class FluidFlowMixin {
    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$spreadTo649(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction dir, net.minecraft.world.level.material.FluidState fluid, CallbackInfo ci) {
        net.minecraft.world.level.material.FlowingFluid self = (net.minecraft.world.level.material.FlowingFluid) (Object) this;
        if (McExtra.onFluidFlow(level, pos)) ci.cancel();
    }
}
