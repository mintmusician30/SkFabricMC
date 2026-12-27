package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.projectile.Projectile. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.projectile.Projectile.class)
public abstract class ProjectileHitMixin {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$onHit459(net.minecraft.world.phys.HitResult hit, CallbackInfo ci) {
        net.minecraft.world.entity.projectile.Projectile self = (net.minecraft.world.entity.projectile.Projectile) (Object) this;
        if (McExtra.onProjectileHit(self, hit)) ci.cancel();
    }
}
