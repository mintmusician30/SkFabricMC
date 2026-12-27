package dev.skfabric.mixin;

import dev.skfabric.mc.McExtra;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * `explosion` event with `exploded blocks`. Target and descriptors checked against the 26.3 server jar with javap:
 * explode()I calls the private calculateExplodedPositions()Ljava/util/List; exactly once. The list uses the explosion's RandomSource, so it
 * cannot be computed twice: when a script listens, the list is computed once at HEAD, shown to the event, and handed back to explode() by the
 * redirect below (identical random consumption to vanilla). With no listener the redirect passes straight through.
 */
@Mixin(net.minecraft.world.level.ServerExplosion.class)
public abstract class ServerExplosionBoomMixin {
    @Shadow @org.spongepowered.asm.mixin.Final @org.spongepowered.asm.mixin.Mutable private boolean fire;
    @Shadow protected abstract List<BlockPos> calculateExplodedPositions();
    @Unique private List<BlockPos> skfabric$prepared;

    @Inject(method = "explode", at = @At("HEAD"), cancellable = true, require = 0)
    private void skfabric$explode929(CallbackInfoReturnable<Integer> ci) {
        net.minecraft.world.level.ServerExplosion self = (net.minecraft.world.level.ServerExplosion) (Object) this;
        boolean[] flag = {this.fire};
        List<BlockPos> blocks = dev.skfabric.engine.Bus.has("explosion") ? new ArrayList<>(this.calculateExplodedPositions()) : null;
        boolean cancel = McExtra.onExplosion(self, flag, blocks);
        this.fire = flag[0];
        this.skfabric$prepared = cancel ? null : blocks;
        if (cancel) ci.setReturnValue(0);
    }

    @Redirect(method = "explode", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/ServerExplosion;calculateExplodedPositions()Ljava/util/List;"), require = 0)
    private List<BlockPos> skfabric$positions(net.minecraft.world.level.ServerExplosion self) {
        List<BlockPos> p = this.skfabric$prepared;
        this.skfabric$prepared = null;
        return p != null ? p : this.calculateExplodedPositions();
    }
}
