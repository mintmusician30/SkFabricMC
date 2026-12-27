package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hooks for WorldBorder.setCenter/setSize/lerpSizeBetween (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.level.border.WorldBorder.class)
public abstract class WorldBorderEventMixin {
    @Inject(method = "setCenter", at = @At("HEAD"), require = 0)
    private void skfabric$center(double x, double z, CallbackInfo ci) { SkriptMixinEvents.border((net.minecraft.world.level.border.WorldBorder) (Object) this, true); }

    @Inject(method = "setSize", at = @At("HEAD"), require = 0)
    private void skfabric$size(double size, CallbackInfo ci) { SkriptMixinEvents.border((net.minecraft.world.level.border.WorldBorder) (Object) this, false); }

    @Inject(method = "lerpSizeBetween", at = @At("HEAD"), require = 0)
    private void skfabric$lerp(double from, double to, long durationMs, long gameTime, CallbackInfo ci) { SkriptMixinEvents.border((net.minecraft.world.level.border.WorldBorder) (Object) this, false); }
}
