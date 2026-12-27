package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.item.ItemEntity. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.item.ItemEntity.class)
public abstract class ItemEntityPickupMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$playerTouch720(net.minecraft.world.entity.player.Player player, CallbackInfo ci) {
        net.minecraft.world.entity.item.ItemEntity self = (net.minecraft.world.entity.item.ItemEntity) (Object) this;
        if (McExtra.onPickup(self, player)) ci.cancel();
    }
}
