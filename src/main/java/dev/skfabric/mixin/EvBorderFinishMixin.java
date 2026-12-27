package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.level.border.BorderStatus;
import net.minecraft.world.level.border.WorldBorder;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(WorldBorder.class)
public abstract class EvBorderFinishMixin {
    private static final ThreadLocal<BorderStatus> BEFORE = new ThreadLocal<>();
    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void skfabric$before(CallbackInfo ci) { BEFORE.set(((WorldBorder) (Object) this).getStatus()); }
    @Inject(method = "tick", at = @At("RETURN"), require = 0)
    private void skfabric$after(CallbackInfo ci) {
        BorderStatus b = BEFORE.get(); BEFORE.remove();
        WorldBorder self = (WorldBorder) (Object) this;
        if (b != null && b != BorderStatus.STATIONARY && self.getStatus() == BorderStatus.STATIONARY && Bus.has("world border finish change")) McHooks.fire("world border finish change", null, "border", self);
    }
}
