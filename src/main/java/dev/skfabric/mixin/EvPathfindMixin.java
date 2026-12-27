package dev.skfabric.mixin;

import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.entity.ai.navigation.PathNavigation;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names verified with javap against 26.3; not run in game. */
@Mixin(PathNavigation.class)
public abstract class EvPathfindMixin {
    @Inject(method = "moveTo(Lnet/minecraft/world/level/pathfinder/Path;D)Z", at = @At("HEAD"), require = 0)
    private void skfabric$path(net.minecraft.world.level.pathfinder.Path path, double speed, CallbackInfoReturnable<Boolean> cir) {
        if (path == null) return;
        McHooks.fire("entity pathfind", Mc.getField(this, PathNavigation.class, "mob"), "path-speed", speed);
    }
}
