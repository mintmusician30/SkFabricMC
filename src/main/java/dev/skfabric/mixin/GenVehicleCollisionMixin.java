package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for `vehicle entity collision` on net.minecraft.world.entity.vehicle.minecart.AbstractMinecart#push (void method). String target and require=0. UNVERIFIED against 26.3 sources. */
@Mixin(targets = "net.minecraft.world.entity.vehicle.minecart.AbstractMinecart")
public abstract class GenVehicleCollisionMixin {
    @Inject(method = "push", at = @At("HEAD"), require = 0)
    private void skfabric$gen(CallbackInfo ci) {
        McHooks.fire("vehicle entity collision", this);
    }
}
