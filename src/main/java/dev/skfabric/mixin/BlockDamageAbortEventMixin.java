package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for ServerPlayerGameMode.handleBlockBreakAction (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.level.ServerPlayerGameMode.class)
public abstract class BlockDamageAbortEventMixin {
    @Shadow @org.spongepowered.asm.mixin.Final protected net.minecraft.server.level.ServerPlayer player;

    @Inject(method = "handleBlockBreakAction", at = @At("HEAD"), require = 0)
    private void skfabric$abort(net.minecraft.core.BlockPos pos, net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action action, net.minecraft.core.Direction face, int maxY, int sequence, CallbackInfo ci) {
        if (action == net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK && this.player != null) SkriptMixinEvents.blockDamageAbort(this.player, pos);
    }
}
