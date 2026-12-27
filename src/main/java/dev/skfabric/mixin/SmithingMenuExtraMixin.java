package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.inventory.SmithingMenu. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.inventory.SmithingMenu.class)
public abstract class SmithingMenuExtraMixin {
    @Inject(method = "createResult", at = @At("RETURN"), require = 0)
    private void skfabric$createResult536(CallbackInfo ci) {
        net.minecraft.world.inventory.SmithingMenu self = (net.minecraft.world.inventory.SmithingMenu) (Object) this;
        McExtra.onMenuPrepare(self, "smithing");
    }
}
