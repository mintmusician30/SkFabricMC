package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for Player.causeFoodExhaustion (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.player.Player.class)
public abstract class FoodExhaustionEventMixin {
    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$exhaustion(float amount, CallbackInfo ci) {
        if (SkriptMixinEvents.exhaustion((net.minecraft.world.entity.player.Player) (Object) this, amount)) ci.cancel();
    }
}
