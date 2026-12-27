package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(ServerLoginPacketListenerImpl.class)
public abstract class EvLoginConnectionMixin {
    @Inject(method = "handleHello", at = @At("HEAD"), require = 0)
    private void skfabric$login(net.minecraft.network.protocol.login.ServerboundHelloPacket pkt, CallbackInfo ci) { McHooks.fire("connection validate login", null, "name", pkt.name()); }
}
