package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for ExperienceOrb.playerTouch (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.ExperienceOrb.class)
public abstract class ExperienceOrbPickupEventMixin {
    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$pickup(net.minecraft.world.entity.player.Player player, CallbackInfo ci) {
        if (SkriptMixinEvents.xpPickup((net.minecraft.world.entity.ExperienceOrb) (Object) this, player)) ci.cancel();
    }
}
