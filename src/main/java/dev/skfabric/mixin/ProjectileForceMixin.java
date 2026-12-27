package dev.skfabric.mixin;

import dev.skfabric.mc.McProducers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * `shoot` with `projectile force`. ProjectileWeaponItem#shoot(ServerLevel, LivingEntity, InteractionHand, ItemStack, List, float power, float
 * uncertainty, boolean crit, LivingEntity target) is the common launch path of bows and crossbows (checked with javap against 26.3); `power` is the
 * launch velocity, which for a bow is getPowerForTime(charge) * 3.0. The event fires at HEAD; a script that changes the force replaces `power`.
 * The two float arguments are the only floats, so ordinal 0 is `power`. Ammo was already drawn when this runs, so the shot cannot be cancelled here.
 */
@Mixin(net.minecraft.world.item.ProjectileWeaponItem.class)
public abstract class ProjectileForceMixin {
    @Inject(method = "shoot", at = @At("HEAD"), require = 0)
    private void skfabric$forceBegin(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LivingEntity shooter, net.minecraft.world.InteractionHand hand, net.minecraft.world.item.ItemStack weapon, java.util.List projectiles, float power, float uncertainty, boolean crit, net.minecraft.world.entity.LivingEntity target, CallbackInfo ci) {
        McProducers.shootBegin(shooter, weapon, power);
    }

    @ModifyVariable(method = "shoot", at = @At("HEAD"), ordinal = 0, argsOnly = true, require = 0)
    private float skfabric$force(float power) { return McProducers.shootForce(power); }
}
