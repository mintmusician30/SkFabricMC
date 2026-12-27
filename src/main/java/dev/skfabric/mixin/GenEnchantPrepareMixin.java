package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for `enchant prepare` on net.minecraft.world.inventory.EnchantmentMenu#slotsChanged (void method). String target and require=0. UNVERIFIED against 26.3 sources. */
@Mixin(targets = "net.minecraft.world.inventory.EnchantmentMenu")
public abstract class GenEnchantPrepareMixin {
    @Inject(method = "slotsChanged", at = @At("HEAD"), require = 0)
    private void skfabric$gen(CallbackInfo ci) {
        McHooks.fire("enchant prepare", this, "enchant-menu", this);
    }
}
