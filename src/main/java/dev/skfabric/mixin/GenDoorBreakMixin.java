package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for `zombie break door` on net.minecraft.world.entity.ai.goal.BreakDoorGoal#start (void method). String target and require=0. UNVERIFIED against 26.3 sources. */
@Mixin(targets = "net.minecraft.world.entity.ai.goal.BreakDoorGoal")
public abstract class GenDoorBreakMixin {
    @Inject(method = "start", at = @At("HEAD"), require = 0)
    private void skfabric$gen(CallbackInfo ci) {
        McHooks.fire("zombie break door", this);
    }
}
