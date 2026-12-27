package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `entity transform`: Mob#convertTo (the 3-argument overload delegates to this one). Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.entity.Mob")
public abstract class GenEntityTransformMixin {
    @Inject(method = "convertTo(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/entity/ConversionParams;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/ConversionParams$AfterConversion;)Lnet/minecraft/world/entity/Mob;", at = @At("HEAD"), require = 0)
    private void skfabric$transform(net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.entity.ConversionParams params, net.minecraft.world.entity.EntitySpawnReason reason, net.minecraft.world.entity.ConversionParams.AfterConversion<?> after, CallbackInfoReturnable<?> cir) {
        McHooks.fire("entity transform", this, "to", type, "transform-reason", reason.name().toLowerCase(java.util.Locale.ROOT));
    }
}
