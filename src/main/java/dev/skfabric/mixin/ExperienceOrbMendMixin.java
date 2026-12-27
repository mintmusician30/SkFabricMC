package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.ExperienceOrb. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.ExperienceOrb.class)
public abstract class ExperienceOrbMendMixin {
    @Inject(method = "repairPlayerItems", at = @At("HEAD"), require = 0)
    private void skfabric$repairPlayerItems282(net.minecraft.server.level.ServerPlayer player, int amount, CallbackInfoReturnable<Integer> cir) {
        net.minecraft.world.entity.ExperienceOrb self = (net.minecraft.world.entity.ExperienceOrb) (Object) this;
        McExtra.onMend(player, amount);
    }
}
