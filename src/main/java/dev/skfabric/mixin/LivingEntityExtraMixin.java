package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hook for net.minecraft.world.entity.LivingEntity. UNVERIFIED against 26.3 sources; require=0 so a wrong target is skipped, not fatal. */
@Mixin(net.minecraft.world.entity.LivingEntity.class)
public abstract class LivingEntityExtraMixin {
    @Inject(method = "heal", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$heal708(float amount, CallbackInfo ci) {
        net.minecraft.world.entity.LivingEntity self = (net.minecraft.world.entity.LivingEntity) (Object) this;
        if (McExtra.onHeal(self, amount)) ci.cancel();
    }
    @Inject(method = "onEquippedItemBroken", at = @At("HEAD"), require = 0)
    private void skfabric$onEquippedItemBroken781(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.EquipmentSlot slot, CallbackInfo ci) {
        net.minecraft.world.entity.LivingEntity self = (net.minecraft.world.entity.LivingEntity) (Object) this;
        McExtra.onItemBreak(self, stack.getItem());
    }
}
