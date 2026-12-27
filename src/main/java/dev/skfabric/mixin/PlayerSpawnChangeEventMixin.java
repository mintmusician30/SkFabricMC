package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for ServerPlayer.setRespawnPosition (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.level.ServerPlayer.class)
public abstract class PlayerSpawnChangeEventMixin {
    @Inject(method = "setRespawnPosition", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$spawnChange(net.minecraft.server.level.ServerPlayer.RespawnConfig a0, boolean showMessage, CallbackInfo ci) {
        if (SkriptMixinEvents.spawnChange((net.minecraft.server.level.ServerPlayer) (Object) this)) ci.cancel();
    }
}
