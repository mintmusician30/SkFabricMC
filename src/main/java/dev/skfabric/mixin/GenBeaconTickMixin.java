package dev.skfabric.mixin;

import dev.skfabric.mc.BeaconTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** `beacon activate/deactivate/toggle` (records 400): BeaconBlockEntity#tick(Level, BlockPos, BlockState, BeaconBlockEntity) is static. */
@Mixin(BeaconBlockEntity.class)
public abstract class GenBeaconTickMixin {
    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private static void skfabric$tick(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BeaconBlockEntity beacon, CallbackInfo ci) {
        BeaconTracker.after(beacon);
    }
}
