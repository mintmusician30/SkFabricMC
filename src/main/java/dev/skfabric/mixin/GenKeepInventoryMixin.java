package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep-inventory support for `keep the inventory` in death events: skips the inventory drop for flagged players. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.entity.player.Player")
public abstract class GenKeepInventoryMixin {
    @Inject(method = "dropEquipment", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$keepDrops(net.minecraft.server.level.ServerLevel level, CallbackInfo ci) {
        if (McHooks.KEEP_INVENTORY.contains(((net.minecraft.world.entity.Entity) (Object) this).getUUID())) ci.cancel();
    }
    @Inject(method = "getBaseExperienceReward", at = @At("RETURN"), cancellable = true, require = 0)
    private void skfabric$keepXp(net.minecraft.server.level.ServerLevel level, CallbackInfoReturnable<Integer> cir) {
        if (McHooks.KEEP_XP.contains(((net.minecraft.world.entity.Entity) (Object) this).getUUID())) cir.setReturnValue(0);
    }
}
