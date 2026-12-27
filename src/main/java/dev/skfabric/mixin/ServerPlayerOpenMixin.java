package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.server.level.ServerPlayer. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.level.ServerPlayer.class)
public abstract class ServerPlayerOpenMixin {
    @Inject(method = "openMenu", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$openMenu894(net.minecraft.world.MenuProvider provider, CallbackInfoReturnable<java.util.OptionalInt> ci) {
        net.minecraft.server.level.ServerPlayer self = (net.minecraft.server.level.ServerPlayer) (Object) this;
        if (McExtra.onOpenMenu(self, provider)) ci.setReturnValue(java.util.OptionalInt.empty());
    }
}
