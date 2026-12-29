package dev.skfabric.mixin;

import dev.skfabric.mc.McEvents;
import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `broadcast`: PlayerList#broadcastSystemMessage(Component, boolean); scripts may cancel it. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.server.players.PlayerList")
public abstract class GenBroadcastMixin {
    @Inject(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$broadcast(net.minecraft.network.chat.Component message, boolean overlay, CallbackInfo ci) {
        if (McEvents.interceptSystemMessage(message)) { ci.cancel(); return; }
        if (McHooks.cancelled("broadcast", null, "message", message.getString())) ci.cancel();
    }
}
