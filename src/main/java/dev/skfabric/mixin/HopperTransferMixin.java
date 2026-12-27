package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Cancels hopper movement before vanilla inventory mutation. Signature is deliberately isolated here for MC updates. */
@Mixin(HopperBlockEntity.class)
public abstract class HopperTransferMixin {
    @Inject(method = "tryMoveItems", at = @At("HEAD"), cancellable = true, require = 0)
    private static void skfabric$beforeTransfer(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.HopperBlockEntity hopper, java.util.function.BooleanSupplier supplier, CallbackInfoReturnable<Boolean> cir) {
        if (McExtra.onHopperTransfer(hopper)) cir.setReturnValue(false);
    }
}
