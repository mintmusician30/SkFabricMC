package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** `slime split` (record 464): AbstractCubeMob#remove(RemovalReason) spawns the children, only when killed. Verified against the 26.3 jar. */
@Mixin(targets = "net.minecraft.world.entity.monster.cubemob.AbstractCubeMob")
public abstract class GenSlimeSplitMixin {
    @Inject(method = "remove", at = @At("HEAD"), require = 0)
    private void skfabric$split(net.minecraft.world.entity.Entity.RemovalReason reason, CallbackInfo ci) {
        if (reason == Entity.RemovalReason.KILLED && dev.skfabric.mc.Mc.tryInvoke(this, "getSplitCount") instanceof Integer n && n > 0) McHooks.fire("slime split", this, "count", (double) n);
    }
}
