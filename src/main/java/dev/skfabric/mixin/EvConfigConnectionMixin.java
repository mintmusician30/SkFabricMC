package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(ServerConfigurationPacketListenerImpl.class)
public abstract class EvConfigConnectionMixin {
    @Inject(method = "startConfiguration", at = @At("HEAD"), require = 0)
    private void skfabric$config(CallbackInfo ci) {
        Object p = Mc.tryInvoke(this, "getOwner");
        McHooks.fire("connection validate config", null, "name", p instanceof com.mojang.authlib.GameProfile g ? g.name() : "");
    }
}
