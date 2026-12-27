package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `piston extend/retract` with `moved blocks`. PistonBaseBlock#moveBlocks(Level, BlockPos, Direction, boolean)Z is private; checked with javap against 26.3. */
@Mixin(net.minecraft.world.level.block.piston.PistonBaseBlock.class)
public abstract class PistonMoveMixin {
    @Inject(method = "moveBlocks", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$moveBlocks805(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.core.Direction dir, boolean extending, CallbackInfoReturnable<Boolean> ci) {
        if (McExtra.onPiston(level, pos, dir, extending)) ci.setReturnValue(false);
    }
}
