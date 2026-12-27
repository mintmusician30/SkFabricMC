package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** `dialog click`: a dialog button created with `add dynamic action button` was pressed. Target verified with javap against 26.3; not run in game. */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class EvDialogClickMixin {
    @Inject(method = "handleCustomClickAction", at = @At("HEAD"), require = 0)
    private void skfabric$click(net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket pkt, CallbackInfo ci) {
        if (!((Object) this instanceof ServerGamePacketListenerImpl g)) return;
        ServerPlayer p = g.player;
        McHooks.fire("dialog click", p, "dialog-id", pkt.id().toString(), "dialog-payload", pkt.payload().map(Object::toString).orElse(""));
    }
}
