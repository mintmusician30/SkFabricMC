package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class EvSignChangeMixin {
    @Inject(method = "updateSignText", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$sign(net.minecraft.network.protocol.game.ServerboundSignUpdatePacket pkt, java.util.List filtered, CallbackInfo ci) {
        ServerPlayer p = ((ServerGamePacketListenerImpl) (Object) this).player;
        if (!(p.level() instanceof net.minecraft.server.level.ServerLevel lv)) return;
        Object[] kv = {"block", new Mc.Blk(lv, pkt.pos()), "lines", new java.util.ArrayList<Object>(pkt.lines()), "side", pkt.slot().name().toLowerCase()};
        McHooks.fire("unchecked sign change", p, kv);
        if (McHooks.cancelled("sign change", p, kv)) ci.cancel();
    }
}
