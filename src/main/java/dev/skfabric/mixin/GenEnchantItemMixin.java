package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `item enchant`: EnchantmentMenu#clickMenuButton returns true when the enchantment was applied. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.inventory.EnchantmentMenu")
public abstract class GenEnchantItemMixin {
    @Inject(method = "clickMenuButton", at = @At("RETURN"), require = 0)
    private void skfabric$enchant(net.minecraft.world.entity.player.Player player, int id, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) McHooks.fire("item enchant", player, "cost", (double) (id + 1));
    }
}
