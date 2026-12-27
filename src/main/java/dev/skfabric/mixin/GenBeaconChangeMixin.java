package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `beacon change effect`: ServerGamePacketListenerImpl#handleSetBeaconPacket, a player choosing beacon powers. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.server.network.ServerGamePacketListenerImpl")
public abstract class GenBeaconChangeMixin {
    @org.spongepowered.asm.mixin.Shadow public net.minecraft.server.level.ServerPlayer player;
    @Inject(method = "handleSetBeaconPacket", at = @At("HEAD"), require = 0)
    private void skfabric$beacon(net.minecraft.network.protocol.game.ServerboundSetBeaconPacket packet, CallbackInfo ci) {
        McHooks.fire("beacon change effect", this.player);
    }
}
