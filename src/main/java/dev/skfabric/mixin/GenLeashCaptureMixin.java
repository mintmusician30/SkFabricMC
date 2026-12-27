package dev.skfabric.mixin;

import dev.skfabric.mc.AdditionalMinecraft;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records the leash holder and the reason a leash ends, while Mob#setLeashData still sees the old data (feeds `unleash reason`). require=0; unverified in game. */
@Mixin(Mob.class)
public abstract class GenLeashCaptureMixin {
    @Shadow private Leashable.LeashData leashData;

    @Inject(method = "setLeashData", at = @At("HEAD"), require = 0)
    private void skfabric$captureLeash(net.minecraft.world.entity.Leashable.LeashData data, CallbackInfo ci) {
        if (data == null && this.leashData != null) AdditionalMinecraft.captureLeash((Mob) (Object) this, this.leashData.leashHolder);
    }
}
