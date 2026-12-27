package dev.skfabric.mixin;

import dev.skfabric.mc.ServerListState;
import net.minecraft.network.protocol.status.ServerStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies `hide ... from the server list`: MinecraftServer#buildPlayerStatus() (private, returns ServerStatus.Players,
 * checked against the 26.3 jar) is post-processed to drop hidden players from the sample and the online count.
 */
@Mixin(net.minecraft.server.MinecraftServer.class)
public abstract class ServerListPlayersMixin {
    @Inject(method = "buildPlayerStatus", at = @At("RETURN"), cancellable = true, require = 0)
    private void skfabric$hidePlayers(CallbackInfoReturnable<net.minecraft.network.protocol.status.ServerStatus.Players> cir) {
        cir.setReturnValue(ServerListState.apply(cir.getReturnValue()));
    }
}
