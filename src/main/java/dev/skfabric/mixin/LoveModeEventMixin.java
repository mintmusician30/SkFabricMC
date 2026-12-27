package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for Animal.setInLove (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.animal.Animal.class)
public abstract class LoveModeEventMixin {
    @Inject(method = "setInLove", at = @At("HEAD"), require = 0)
    private void skfabric$love(net.minecraft.world.entity.player.Player cause, CallbackInfo ci) {
        SkriptMixinEvents.love((net.minecraft.world.entity.Entity) (Object) this, cause);
    }
}
