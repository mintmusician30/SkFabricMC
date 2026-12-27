package dev.skfabric.mixin;

import dev.skfabric.mc.McProducers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks container closes caused by the player leaving (PlayerList#remove(ServerPlayer)V, checked with javap against 26.3). */
@Mixin(net.minecraft.server.players.PlayerList.class)
public abstract class PlayerListCloseReasonMixin {
    @Inject(method = "remove", at = @At("HEAD"), require = 0)
    private void skfabric$removeBegin(net.minecraft.server.level.ServerPlayer player, CallbackInfo ci) { McProducers.closeBegin("disconnect"); }
    @Inject(method = "remove", at = @At("RETURN"), require = 0)
    private void skfabric$removeEnd(net.minecraft.server.level.ServerPlayer player, CallbackInfo ci) { McProducers.closeEnd("disconnect"); }
}
