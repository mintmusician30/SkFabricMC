package dev.skfabric.mixin;

import dev.skfabric.mc.AdditionalMinecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for `unleash` on net.minecraft.world.entity.Mob#dropLeash (void method). String target and require=0. UNVERIFIED against 26.3 sources. */
@Mixin(targets = "net.minecraft.world.entity.Mob")
public abstract class GenUnleashMixin {
    @Inject(method = "onLeashRemoved", at = @At("HEAD"), require = 0)
    private void skfabric$gen(CallbackInfo ci) {
        AdditionalMinecraft.onLeashRemoved((net.minecraft.world.entity.Mob) (Object) this);
    }
}
