package dev.skfabric.mixin;

import dev.skfabric.mc.AdditionalMinecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Source of the `vehicle block collision` event (minecarts and boats). require=0; unverified in game. */
@Mixin(Entity.class)
public abstract class VehicleBlockCollisionMixin {
    @Inject(method = "move", at = @At("RETURN"), require = 0)
    private void skfabric$vehicleBlockCollision(net.minecraft.world.entity.MoverType type, net.minecraft.world.phys.Vec3 delta, CallbackInfo ci) {
        AdditionalMinecraft.onVehicleMove((Entity) (Object) this, delta);
    }
}
