package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `ready arrow`: Player#getProjectile picks the ammunition for a bow or crossbow. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.entity.player.Player")
public abstract class GenReadyArrowMixin {
    @Inject(method = "getProjectile", at = @At("RETURN"), require = 0)
    private void skfabric$arrow(net.minecraft.world.item.ItemStack weapon, CallbackInfoReturnable<net.minecraft.world.item.ItemStack> cir) {
        net.minecraft.world.item.ItemStack ammo = cir.getReturnValue();
        if (ammo != null && !ammo.isEmpty()) McHooks.fire("ready arrow", this, "item", ammo, "weapon", weapon);
    }
}
