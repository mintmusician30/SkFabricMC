package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(Villager.class)
public abstract class EvVillagerTradeMixin {
    @Inject(method = "updateTrades", at = @At("HEAD"), require = 0)
    private void skfabric$trades(net.minecraft.server.level.ServerLevel level, CallbackInfo ci) { McHooks.fire("villager acquire trade", (Villager) (Object) this); }
}
