package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.server.level.ServerPlayer;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(ServerPlayer.class)
public abstract class EvGameModeMixin {
    @Inject(method = "setGameMode", at = @At("HEAD"), require = 0)
    private void skfabric$gm(net.minecraft.world.level.GameType type, CallbackInfoReturnable<Boolean> cir) {
        McHooks.fire("gamemode change", this, "gamemode", type.getName());
    }
}
