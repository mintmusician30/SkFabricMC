package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for Entity.thunderHit (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.Entity.class)
public abstract class LightningStruckEventMixin {
    @Inject(method = "thunderHit", at = @At("HEAD"), require = 0)
    private void skfabric$thunderHit(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt, CallbackInfo ci) {
        SkriptMixinEvents.lightning((net.minecraft.world.entity.Entity) (Object) this, bolt);
    }
}
