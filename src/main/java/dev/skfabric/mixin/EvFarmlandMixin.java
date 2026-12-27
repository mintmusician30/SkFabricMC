package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.RandomSource;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(FarmlandBlock.class)
public abstract class EvFarmlandMixin {
    private static final ThreadLocal<Integer> BEFORE = new ThreadLocal<>();
    @Inject(method = "fallOn", at = @At("HEAD"), require = 0)
    private void skfabric$trample(net.minecraft.world.level.Level level, net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.Entity entity, double fall, CallbackInfo ci) { McHooks.fireAt("block interact", level, pos, "entity", entity); }
    @Inject(method = "randomTick", at = @At("HEAD"), require = 0)
    private void skfabric$before(net.minecraft.world.level.block.state.BlockState state, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.util.RandomSource rnd, CallbackInfo ci) { BEFORE.set(state.getValue(FarmlandBlock.MOISTURE)); }
    @Inject(method = "randomTick", at = @At("RETURN"), require = 0)
    private void skfabric$after(net.minecraft.world.level.block.state.BlockState state, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.util.RandomSource rnd, CallbackInfo ci) {
        Integer b = BEFORE.get(); BEFORE.remove(); if (b == null) return;
        BlockState now = level.getBlockState(pos);
        if (now.is(state.getBlock()) && now.getValue(FarmlandBlock.MOISTURE) != b) McHooks.fireAt("moisture change", level, pos, "moisture", (double) now.getValue(FarmlandBlock.MOISTURE));
    }
}
