package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.animal.sheep.Sheep. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.animal.sheep.Sheep.class)
public abstract class SheepShearMixin {
    @Inject(method = "shear", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$shear931(net.minecraft.server.level.ServerLevel level, net.minecraft.sounds.SoundSource source, net.minecraft.world.item.ItemStack tool, CallbackInfo ci) {
        net.minecraft.world.entity.animal.sheep.Sheep self = (net.minecraft.world.entity.animal.sheep.Sheep) (Object) this;
        if (McExtra.onShear(self, tool)) ci.cancel();
    }
}
