package dev.skfabric.mixin;

import dev.skfabric.mc.McProducers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * `egg throw` with `hatching number` / `hatching entity type`. ThrownEgg#onHit(HitResult) rolls nextInt(8) (hatch), then nextInt(32) (four
 * instead of one) and spawns EntityType.CHICKEN; checked with javap against 26.3. When a script listens, the same two rolls are made at HEAD
 * (same RandomSource, same order), the event sees the outcome, and the redirected calls replay it. Cancelling the event: the egg breaks and
 * spawns nothing. Scripts may set the hatching number to 0 (no hatch), 1 or 4: other values snap to what vanilla can express.
 */
@Mixin(net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg.class)
public abstract class GenEggThrowMixin {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$eggBegin(net.minecraft.world.phys.HitResult hit, CallbackInfo ci) {
        net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg self = (net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg) (Object) this;
        if (McProducers.eggBegin(self, self.getOwner())) { ci.cancel(); self.discard(); }
    }

    @Redirect(method = "onHit", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"), require = 0)
    private int skfabric$eggRoll(net.minecraft.util.RandomSource random, int bound) { return McProducers.eggRoll(random, bound); }

    @Inject(method = "onHit", at = @At("RETURN"), require = 0)
    private void skfabric$eggEnd(net.minecraft.world.phys.HitResult hit, CallbackInfo ci) { McProducers.eggEnd(); }
}
