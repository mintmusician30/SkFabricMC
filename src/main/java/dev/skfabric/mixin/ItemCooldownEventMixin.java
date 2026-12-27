package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for ServerItemCooldowns.onCooldownStarted (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.item.ServerItemCooldowns.class)
public abstract class ItemCooldownEventMixin {
    @Shadow private net.minecraft.server.level.ServerPlayer player;

    @Inject(method = "onCooldownStarted", at = @At("HEAD"), require = 0)
    private void skfabric$cooldown(net.minecraft.resources.Identifier group, int ticks, CallbackInfo ci) {
        if (this.player != null) SkriptMixinEvents.itemCooldown(this.player, group.toString(), ticks);
    }
}
