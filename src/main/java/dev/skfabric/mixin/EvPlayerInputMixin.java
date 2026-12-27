package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class EvPlayerInputMixin {
    private static final java.util.Map<java.util.UUID, net.minecraft.world.entity.player.Input> LAST = new java.util.concurrent.ConcurrentHashMap<>();
    @Inject(method = "handlePlayerInput", at = @At("HEAD"), require = 0)
    private void skfabric$input(net.minecraft.network.protocol.game.ServerboundPlayerInputPacket pkt, CallbackInfo ci) {
        ServerPlayer p = ((ServerGamePacketListenerImpl) (Object) this).player;
        var now = pkt.input(); var old = LAST.put(p.getUUID(), now);
        if (old == null) old = net.minecraft.world.entity.player.Input.EMPTY;
        String[] names = {"forward", "backward", "left", "right", "jump", "shift", "sprint"};
        boolean[] a = {old.forward(), old.backward(), old.left(), old.right(), old.jump(), old.shift(), old.sprint()};
        boolean[] b = {now.forward(), now.backward(), now.left(), now.right(), now.jump(), now.shift(), now.sprint()};
        for (int i = 0; i < names.length; i++) if (a[i] != b[i]) { McHooks.fire("input key toggle", p, "input-key", names[i], "pressed", b[i]); McHooks.fire(b[i] ? "input key press" : "input key release", p, "input-key", names[i], "pressed", b[i]); }
    }
}
