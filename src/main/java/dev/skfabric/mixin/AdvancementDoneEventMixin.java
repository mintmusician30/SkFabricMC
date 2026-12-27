package dev.skfabric.mixin;

import dev.skfabric.mc.SkriptMixinEvents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for PlayerAdvancements.award (verified present in 26.3); require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.server.PlayerAdvancements.class)
public abstract class AdvancementDoneEventMixin {
    @Shadow private net.minecraft.server.level.ServerPlayer player;

    @Inject(method = "award", at = @At("RETURN"), require = 0)
    private void skfabric$awarded(net.minecraft.advancements.AdvancementHolder holder, java.lang.String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue()) && this.player != null) SkriptMixinEvents.advancement(this.player, holder);
    }
}
