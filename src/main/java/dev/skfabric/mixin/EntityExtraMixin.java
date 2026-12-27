package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.Entity. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.Entity.class)
public abstract class EntityExtraMixin {
    @Inject(method = "hurtOrSimulate", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$vehicleDamage(net.minecraft.world.damagesource.DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        net.minecraft.world.entity.Entity self = (net.minecraft.world.entity.Entity) (Object) this;
        if (McExtra.onVehicleDamage(self, source, amount)) cir.setReturnValue(false);
    }
    @Inject(method = "hurtOrSimulate", at = @At("RETURN"), require = 0)
    private void skfabric$vehicleDestroy(net.minecraft.world.damagesource.DamageSource source, float amount, CallbackInfoReturnable<Boolean> ci) {
        net.minecraft.world.entity.Entity self = (net.minecraft.world.entity.Entity) (Object) this;
        McExtra.onVehicleDamageResult(self);
    }
    @Inject(method = "igniteForSeconds", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$igniteForSeconds266(float seconds, CallbackInfo ci) {
        net.minecraft.world.entity.Entity self = (net.minecraft.world.entity.Entity) (Object) this;
        if (McExtra.onCombust(self, seconds)) ci.cancel();
    }
    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$startRiding600(net.minecraft.world.entity.Entity vehicle, boolean force, boolean sendEventAndTriggers, CallbackInfoReturnable<Boolean> ci) {
        net.minecraft.world.entity.Entity self = (net.minecraft.world.entity.Entity) (Object) this;
        if (McExtra.onMount(self, vehicle)) ci.setReturnValue(false);
    }
    @Inject(method = "removeVehicle", at = @At("HEAD"), require = 0)
    private void skfabric$removeVehicle767(CallbackInfo ci) {
        net.minecraft.world.entity.Entity self = (net.minecraft.world.entity.Entity) (Object) this;
        McExtra.onDismount(self);
    }
}
