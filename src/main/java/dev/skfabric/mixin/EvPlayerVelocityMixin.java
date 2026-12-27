package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(ServerEntity.class)
public abstract class EvPlayerVelocityMixin {
    @Inject(method = "sendChanges", at = @At("HEAD"), require = 0)
    private void skfabric$velocity(CallbackInfo ci) {
        if (!(Mc.getField(this, ServerEntity.class, "entity") instanceof ServerPlayer p) || !p.syncVelocity) return;
        var v = p.getDeltaMovement();
        Object[] kv = {"velocity", new dev.skfabric.engine.Types.Vector(v.x, v.y, v.z)};
        McHooks.fire("player velocity", p, kv); McHooks.fire("player velocity change", p, kv);
    }
}
