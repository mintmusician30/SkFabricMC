package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.inventory.GrindstoneMenu. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.inventory.GrindstoneMenu.class)
public abstract class GrindstoneMenuExtraMixin {
    @Inject(method = "createResult", at = @At("RETURN"), require = 0)
    private void skfabric$createResult464(CallbackInfo ci) {
        net.minecraft.world.inventory.GrindstoneMenu self = (net.minecraft.world.inventory.GrindstoneMenu) (Object) this;
        McExtra.onMenuPrepare(self, "grindstone");
    }
}
