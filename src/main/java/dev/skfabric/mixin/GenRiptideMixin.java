package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for `riptide` on net.minecraft.world.entity.player.Player#startAutoSpinAttack (void method). String target and require=0. UNVERIFIED against 26.3 sources. */
@Mixin(targets = "net.minecraft.world.entity.player.Player")
public abstract class GenRiptideMixin {
    @Inject(method = "startAutoSpinAttack", at = @At("HEAD"), require = 0)
    private void skfabric$gen(CallbackInfo ci) {
        McHooks.fire("riptide", this);
    }
}
