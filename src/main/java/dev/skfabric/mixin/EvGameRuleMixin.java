package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(GameRules.class)
public abstract class EvGameRuleMixin {
    @Inject(method = "set", at = @At("HEAD"), require = 0)
    private <T> void skfabric$rule(GameRule<T> rule, T value, MinecraftServer server, CallbackInfo ci) {
        if (Bus.has("world game rule change")) McHooks.fire("world game rule change", null, "gamerule", rule.id(), "value", String.valueOf(value));
    }
}
