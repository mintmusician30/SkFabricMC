package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `block drop`: Block#dropResources (both the Level and the 6-argument player/tool variants). Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.level.block.Block")
public abstract class GenBlockDropMixin {
    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V", at = @At("HEAD"), require = 0)
    private static void skfabric$drop3(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, CallbackInfo ci) {
        McHooks.fireAt("block drop", level, pos, "block-item", new net.minecraft.world.item.ItemStack(state.getBlock().asItem()));
    }
    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V", at = @At("HEAD"), require = 0)
    private static void skfabric$drop6(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.entity.BlockEntity be, net.minecraft.world.entity.Entity breaker, net.minecraft.world.item.ItemStack tool, CallbackInfo ci) {
        McHooks.fireAt("block drop", level, pos, "block-item", new net.minecraft.world.item.ItemStack(state.getBlock().asItem()), "tool", tool, "breaker", breaker);
    }
}
