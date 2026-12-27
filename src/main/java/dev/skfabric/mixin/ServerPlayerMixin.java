package dev.skfabric.mixin;

import dev.skfabric.mc.McEvents;
import dev.skfabric.mc.McProducers;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * `on inventory close` plus the `inventory close reason`. Vanilla's doCloseContainer() takes no reason, so the reason is the code path that was
 * running when it was called: `player` (close packet, see ClosePacketReasonMixin), `disconnect` (PlayerList#remove), `opened another inventory`
 * (openMenu closes the previous menu), `death` (die) or `teleport` (teleport). Anything else is reported as `unknown`.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @Inject(method = "doCloseContainer", at = @At("HEAD"), require = 0)
    private void skfabric$close(CallbackInfo ci) {
        McEvents.onClose((ServerPlayer) (Object) this);
    }

    @Inject(method = "openMenu", at = @At("HEAD"), require = 0)
    private void skfabric$openBegin(net.minecraft.world.MenuProvider provider, CallbackInfoReturnable<java.util.OptionalInt> cir) { McProducers.closeBegin("opened another inventory"); }
    @Inject(method = "openMenu", at = @At("RETURN"), require = 0)
    private void skfabric$openEnd(net.minecraft.world.MenuProvider provider, CallbackInfoReturnable<java.util.OptionalInt> cir) { McProducers.closeEnd("opened another inventory"); }

    @Inject(method = "die", at = @At("HEAD"), require = 0)
    private void skfabric$dieBegin(net.minecraft.world.damagesource.DamageSource source, CallbackInfo ci) { McProducers.closeBegin("death"); }
    @Inject(method = "die", at = @At("RETURN"), require = 0)
    private void skfabric$dieEnd(net.minecraft.world.damagesource.DamageSource source, CallbackInfo ci) { McProducers.closeEnd("death"); }

    @Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;", at = @At("HEAD"), require = 0)
    private void skfabric$tpBegin(net.minecraft.world.level.portal.TeleportTransition t, CallbackInfoReturnable<ServerPlayer> ci) { McProducers.closeBegin("teleport"); }
    @Inject(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;", at = @At("RETURN"), require = 0)
    private void skfabric$tpEnd(net.minecraft.world.level.portal.TeleportTransition t, CallbackInfoReturnable<ServerPlayer> ci) { McProducers.closeEnd("teleport"); }
}
