package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class EvFurnaceFuelMixin {
    @Inject(method = "consumeFuel", at = @At("HEAD"), require = 0)
    private static void skfabric$fuel(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos, net.minecraft.core.NonNullList items, net.minecraft.world.item.ItemStack fuel, CallbackInfo ci) {
        McHooks.fireAt("furnace fuel burn", level, pos, "item", fuel.copy());
    }
}
