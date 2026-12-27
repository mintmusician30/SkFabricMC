package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Generated hook for `trade` on net.minecraft.world.entity.npc.villager.Villager#notifyTrade. The target is a string and require=0, so a class or method that was
 * renamed in 26.3 is skipped (the event then never fires) instead of crashing startup. UNVERIFIED against 26.3 sources.
 */
@Mixin(targets = "net.minecraft.world.entity.npc.villager.Villager")
public abstract class GenVillagerTradeMixin {
    @Inject(method = "rewardTradeXp", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$gen(CallbackInfo ci) {
        Object self = this;
        McHooks.fire("trade", self, "player", dev.skfabric.mc.Mc.tryInvoke(self, "getTradingPlayer"));
    }
}
