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
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(CrafterBlock.class)
public abstract class EvCrafterMixin {
    @Inject(method = "dispenseFrom", at = @At("HEAD"), require = 0)
    private void skfabric$craft(net.minecraft.world.level.block.state.BlockState state, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, CallbackInfo ci) { McHooks.fireAt("crafter craft", level, pos); }
}
