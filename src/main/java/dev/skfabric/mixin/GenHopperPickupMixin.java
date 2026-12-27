package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `inventory pickup`: HopperBlockEntity#addItem(Container, ItemEntity), a hopper or hopper minecart sucking an item entity. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.level.block.entity.HopperBlockEntity")
public abstract class GenHopperPickupMixin {
    @Inject(method = "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/entity/item/ItemEntity;)Z", at = @At("HEAD"), require = 0)
    private static void skfabric$pickup(net.minecraft.world.Container container, net.minecraft.world.entity.item.ItemEntity item, CallbackInfoReturnable<Boolean> cir) {
        McHooks.fire("inventory pickup", item, "item", item.getItem(), "inventory", container);
    }
}
