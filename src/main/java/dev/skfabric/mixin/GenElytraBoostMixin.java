package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `elytra boost`: a firework rocket that is attached to a gliding entity on its first tick. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.entity.projectile.FireworkRocketEntity")
public abstract class GenElytraBoostMixin {
    @org.spongepowered.asm.mixin.Shadow private net.minecraft.world.entity.LivingEntity attachedToEntity;
    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void skfabric$boost(CallbackInfo ci) {
        net.minecraft.world.entity.projectile.FireworkRocketEntity self = (net.minecraft.world.entity.projectile.FireworkRocketEntity) (Object) this;
        if (self.tickCount == 0 && this.attachedToEntity != null) dev.skfabric.mc.PumpkinFinalMinecraft.onElytraBoost(this.attachedToEntity, self);
    }
}
