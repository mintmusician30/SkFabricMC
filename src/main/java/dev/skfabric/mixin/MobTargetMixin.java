package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.Mob. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.Mob.class)
public abstract class MobTargetMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$setTarget163(net.minecraft.world.entity.LivingEntity target, CallbackInfo ci) {
        net.minecraft.world.entity.Mob self = (net.minecraft.world.entity.Mob) (Object) this;
        if (McExtra.onTarget(self, target)) ci.cancel();
    }
}
