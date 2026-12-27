package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets a script veto a redstone wire power recalculation. */
@Mixin(RedstoneWireBlock.class)
public abstract class RedstoneEventMixin {
    @Inject(method = "updatePowerStrength", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$redstone(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.redstone.Orientation orientation, boolean shapeUpdate, CallbackInfo ci) {
        if (McExtra.onRedstone(level, pos)) ci.cancel();
    }
}
