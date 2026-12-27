package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cancellable neighbour-update/physics hook (26.x routes shape updates through the block state). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockPhysicsMixin {
    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$blockPhysics(LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction, BlockPos neighbourPos, BlockState neighbour, RandomSource random, CallbackInfoReturnable<BlockState> cir) {
        BlockState state = (BlockState) (Object) this;
        if (McExtra.onBlockPhysics(level, pos, state)) cir.setReturnValue(state);
    }
}
