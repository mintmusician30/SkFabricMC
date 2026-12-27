package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** `stonecutting`: the result slot of StonecutterMenu (anonymous class $2) when a player takes the cut item. Target and signature checked against the 26.3 server jar with javap; require=0 so a future rename disables the event instead of crashing startup. */
@Mixin(targets = "net.minecraft.world.inventory.StonecutterMenu$2")
public abstract class GenStonecuttingMixin {
    @Inject(method = "onTake", at = @At("HEAD"), require = 0)
    private void skfabric$cut(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack, CallbackInfo ci) {
        McHooks.fire("stonecutting", player, "item", stack);
    }
}
