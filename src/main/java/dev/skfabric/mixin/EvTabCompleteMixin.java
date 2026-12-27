package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class EvTabCompleteMixin {
    @Inject(method = "handleCustomCommandSuggestions", at = @At("HEAD"), require = 0)
    private void skfabric$tab(net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket pkt, CallbackInfo ci) {
        McHooks.fire("tab complete", ((ServerGamePacketListenerImpl) (Object) this).player, "command", pkt.command());
    }
}
