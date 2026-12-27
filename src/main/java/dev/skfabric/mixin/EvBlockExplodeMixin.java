package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.level.ServerExplosion;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(ServerExplosion.class)
public abstract class EvBlockExplodeMixin {
    @Inject(method = "explode", at = @At("HEAD"), require = 0)
    private void skfabric$boom(CallbackInfoReturnable<Integer> cir) {
        ServerExplosion self = (ServerExplosion) (Object) this;
        if (self.getDirectSourceEntity() != null) return;
        var c = self.center();
        McHooks.fireAt("block explode", self.level(), net.minecraft.core.BlockPos.containing(c.x, c.y, c.z));
    }
}
