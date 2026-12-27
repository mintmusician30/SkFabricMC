package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hook for `world save` (Pumpkin record 528) on net.minecraft.server.level.ServerLevel#save. String target and require=0, so a rename
 * in 26.3 skips the hook instead of crashing startup. UNVERIFIED against 26.3 sources.
 */
@Mixin(targets = "net.minecraft.server.level.ServerLevel")
public abstract class GenWorldSaveMixin {
    @Inject(method = "save", at = @At("HEAD"), require = 0)
    private void skfabric$worldSave(CallbackInfo ci) {
        McHooks.fire("world save", this, "world", this);
    }
}
