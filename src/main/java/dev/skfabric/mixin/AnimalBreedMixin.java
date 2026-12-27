package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.animal.Animal. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.animal.Animal.class)
public abstract class AnimalBreedMixin {
    @Inject(method = "spawnChildFromBreeding", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$spawnChildFromBreeding30(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.animal.Animal partner, CallbackInfo ci) {
        net.minecraft.world.entity.animal.Animal self = (net.minecraft.world.entity.animal.Animal) (Object) this;
        if (McExtra.onBreed(self, partner)) ci.cancel();
    }
}
