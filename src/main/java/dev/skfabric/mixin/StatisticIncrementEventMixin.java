package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for ServerStatsCounter.setValue (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.stats.ServerStatsCounter.class)
public abstract class StatisticIncrementEventMixin {
    @Inject(method = "setValue", at = @At("HEAD"), require = 0)
    private void skfabric$stat(net.minecraft.world.entity.player.Player player, net.minecraft.stats.Stat stat, int value, CallbackInfo ci) {
        SkriptMixinEvents.statistic(player, stat, value);
    }
}
