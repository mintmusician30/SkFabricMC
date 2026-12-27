package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hook for Sheep.setColor (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.animal.sheep.Sheep.class)
public abstract class SheepDyeEventMixin {
    @Inject(method = "setColor", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$dye(net.minecraft.world.item.DyeColor color, CallbackInfo ci) {
        if (SkriptMixinEvents.dye((net.minecraft.world.entity.Entity) (Object) this, color)) ci.cancel();
    }
}
