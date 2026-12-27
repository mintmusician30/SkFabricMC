package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class EvUnknownEntityClickMixin {
    @Inject(method = "handleInteract", at = @At("HEAD"), require = 0)
    private void skfabric$right(net.minecraft.network.protocol.game.ServerboundInteractPacket pkt, CallbackInfo ci) {
        ServerPlayer p = ((ServerGamePacketListenerImpl) (Object) this).player;
        if (!(p.level() instanceof ServerLevel lv) || lv.getEntityOrPart(pkt.entityId()) != null) return;
        String hand = pkt.hand() == net.minecraft.world.InteractionHand.MAIN_HAND ? "main" : "off";
        McHooks.fire("click unknown entity", p, "hand", hand);
        McHooks.fire("right click unknown entity", p, "hand", hand);
    }
    @Inject(method = "handleAttack", at = @At("HEAD"), require = 0)
    private void skfabric$left(net.minecraft.network.protocol.game.ServerboundAttackPacket pkt, CallbackInfo ci) {
        ServerPlayer p = ((ServerGamePacketListenerImpl) (Object) this).player;
        if (!(p.level() instanceof ServerLevel lv) || lv.getEntityOrPart(pkt.entityId()) != null) return;
        McHooks.fire("click unknown entity", p, "hand", "main");
        McHooks.fire("left click unknown entity", p, "hand", "main");
    }
}
