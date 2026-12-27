package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.animal.fish.AbstractFish;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
/** `bucket catch`: right-clicking a AbstractFish with a water bucket picks it up (the entity is removed). */
@Mixin(AbstractFish.class)
public abstract class EvBucketCatchAbstractFishMixin {
    @Inject(method = "mobInteract", at = @At("RETURN"), require = 0)
    private void skfabric$bucket(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, CallbackInfoReturnable<net.minecraft.world.InteractionResult> cir) {
        Entity self = (Entity) (Object) this;
        if (cir.getReturnValue() != null && cir.getReturnValue().consumesAction() && self.isRemoved()) McHooks.fire("bucket catch", self, "catcher", player);
    }
}
