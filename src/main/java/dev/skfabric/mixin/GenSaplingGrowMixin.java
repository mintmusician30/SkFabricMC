package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `tree grow`: SaplingBlock#advanceTree grows the tree (random tick or bone meal). Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.level.block.SaplingBlock")
public abstract class GenSaplingGrowMixin {
    @Inject(method = "advanceTree", at = @At("HEAD"), require = 0)
    private void skfabric$grow(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.util.RandomSource random, CallbackInfo ci) {
        McHooks.fireAt("tree grow", level, pos);
    }
}
