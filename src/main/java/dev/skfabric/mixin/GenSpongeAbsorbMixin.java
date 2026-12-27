package dev.skfabric.mixin;

import dev.skfabric.mc.McProducers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * `sponge absorb` with `absorbed blocks`. SpongeBlock#tryAbsorbWater(Level, BlockPos) runs a breadth-first search whose node function is the
 * synthetic lambda$removeWaterBreadthFirstSearch$1(BlockPos origin, Level, BlockPos node); it returns ACCEPT for every node whose water it
 * removed (and for the origin, which is skipped here). The lambda name is a compiler artefact of the 26.3 jar: require=0 so a different build
 * disables the event instead of crashing. The event fires after the water is gone, so it cannot be cancelled.
 */
@Mixin(net.minecraft.world.level.block.SpongeBlock.class)
public abstract class GenSpongeAbsorbMixin {
    @Inject(method = "tryAbsorbWater", at = @At("HEAD"), require = 0)
    private void skfabric$spongeBegin(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, CallbackInfo cir) { McProducers.spongeBegin(); }

    @Inject(method = "lambda$removeWaterBreadthFirstSearch$1", at = @At("RETURN"), require = 0)
    private static void skfabric$spongeNode(net.minecraft.core.BlockPos origin, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos node, CallbackInfoReturnable<net.minecraft.core.BlockPos.TraversalNodeStatus> cir) {
        if (cir.getReturnValue() == BlockPos.TraversalNodeStatus.ACCEPT && !node.equals(origin)) McProducers.spongeAbsorbed(node);
    }

    @Inject(method = "tryAbsorbWater", at = @At("RETURN"), require = 0)
    private void skfabric$spongeEnd(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, CallbackInfo ci) { McProducers.spongeEnd(level, pos); }
}
