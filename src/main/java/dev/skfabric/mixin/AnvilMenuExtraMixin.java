package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.inventory.AnvilMenu. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.inventory.AnvilMenu.class)
public abstract class AnvilMenuExtraMixin {
    @Inject(method = "createResult", at = @At("RETURN"), require = 0)
    private void skfabric$createResult724(CallbackInfo ci) {
        net.minecraft.world.inventory.AnvilMenu self = (net.minecraft.world.inventory.AnvilMenu) (Object) this;
        McExtra.onMenuPrepare(self, "anvil prepare");
    }
    @Inject(method = "onTake", at = @At("HEAD"), require = 0)
    private void skfabric$onTake799(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack, CallbackInfo ci) {
        net.minecraft.world.inventory.AnvilMenu self = (net.minecraft.world.inventory.AnvilMenu) (Object) this;
        McExtra.onMenuResult(player, "anvil result", stack);
    }
}
