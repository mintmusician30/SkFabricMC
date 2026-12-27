package dev.skfabric.mixin;

import dev.skfabric.mc.McEvents;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** `on consume`: fires when a food/potion finishes being used (not cancellable). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "completeUsingItem", at = @At("HEAD"), require = 0)
    private void skfabric$consume(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        McEvents.onConsume(self, self.getUseItem());
    }
}
