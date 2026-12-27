package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `enderman anger`: Enderman#setTarget receiving a player target while it had none. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.entity.monster.Enderman")
public abstract class GenEndermanAngerMixin {
    @Inject(method = "setTarget", at = @At("HEAD"), require = 0)
    private void skfabric$anger(net.minecraft.world.entity.LivingEntity target, CallbackInfo ci) {
        net.minecraft.world.entity.monster.Enderman self = (net.minecraft.world.entity.monster.Enderman) (Object) this;
        if (target instanceof net.minecraft.world.entity.player.Player && self.getTarget() == null) McHooks.fire("enderman anger", self, "target", target);
    }
}
