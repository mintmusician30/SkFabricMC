package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Generated hook for `arm swing` on net.minecraft.world.entity.LivingEntity#swing. The target is a string and require=0, so a class or method that was
 * renamed in 26.3 is skipped (the event then never fires) instead of crashing startup. UNVERIFIED against 26.3 sources.
 */
@Mixin(targets = "net.minecraft.world.entity.LivingEntity")
public abstract class GenArmSwingMixin {
    @Inject(method = "swing", at = @At("HEAD"), require = 0)
    private void skfabric$gen(net.minecraft.world.InteractionHand hand, net.minecraft.world.item.component.SwingAnimation animation, boolean sendPacket, CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (!(self instanceof net.minecraft.server.level.ServerPlayer)) return;
        McHooks.fire("arm swing", self);
    }
}
