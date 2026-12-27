package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `death` for players now fires at the head of ServerPlayer#die (before drops) so scripts can `keep the inventory`; restoreFrom then copies the old inventory/experience for flagged players. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.server.level.ServerPlayer")
public abstract class GenPlayerDeathMixin {
    @Inject(method = "die", at = @At("HEAD"), require = 0)
    private void skfabric$die(net.minecraft.world.damagesource.DamageSource source, CallbackInfo ci) {
        dev.skfabric.mc.McEvents.firePlayerDeath((net.minecraft.server.level.ServerPlayer) (Object) this, source);
    }
    @Inject(method = "restoreFrom", at = @At("HEAD"), require = 0)
    private void skfabric$restore(net.minecraft.server.level.ServerPlayer old, boolean alive, CallbackInfo ci) {
        net.minecraft.server.level.ServerPlayer self = (net.minecraft.server.level.ServerPlayer) (Object) this;
        java.util.UUID id = old.getUUID();
        if (!alive && McHooks.KEEP_INVENTORY.remove(id)) self.getInventory().replaceWith(old.getInventory());
        if (!alive && McHooks.KEEP_XP.remove(id)) { self.experienceLevel = old.experienceLevel; self.totalExperience = old.totalExperience; self.experienceProgress = old.experienceProgress; }
    }
}
