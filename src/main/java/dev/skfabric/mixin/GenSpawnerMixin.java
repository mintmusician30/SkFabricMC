package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Marks entities created while a mob spawner is ticking (read by the `from a mob spawner` conditions). UNVERIFIED against
 * 26.3; require=0 so a renamed target is skipped and the conditions then simply report false.
 */
@Mixin(targets = "net.minecraft.world.level.BaseSpawner")
public abstract class GenSpawnerMixin {
    @Inject(method = "serverTick", at = @At("HEAD"), require = 0)
    private void skfabric$enter(CallbackInfo ci) { McHooks.inSpawner = true; }
    @Inject(method = "serverTick", at = @At("RETURN"), require = 0)
    private void skfabric$leave(CallbackInfo ci) { McHooks.inSpawner = false; }
}
