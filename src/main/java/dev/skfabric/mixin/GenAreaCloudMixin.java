package dev.skfabric.mixin;

import dev.skfabric.mc.McProducers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * `area effect cloud effect` with `affected entities`. AreaEffectCloud#serverTick(ServerLevel) records each entity it applies effects to with
 * exactly one Map#put (the `victims` cooldown map) per entity; that put is redirected to collect them, and the event fires at the end of the
 * tick only if something was affected. Checked with javap against 26.3 (serverTick contains a single Map.put call).
 */
@Mixin(net.minecraft.world.entity.AreaEffectCloud.class)
public abstract class GenAreaCloudMixin {
    @Inject(method = "serverTick", at = @At("HEAD"), require = 0)
    private void skfabric$cloudBegin(net.minecraft.server.level.ServerLevel level, CallbackInfo ci) { McProducers.cloudBegin(); }

    @Redirect(method = "serverTick", at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), require = 0)
    private Object skfabric$cloudVictim(java.util.Map<Object, Object> victims, Object entity, Object expiry) {
        McProducers.cloudAffected(entity);
        return victims.put(entity, expiry);
    }

    @Inject(method = "serverTick", at = @At("RETURN"), require = 0)
    private void skfabric$cloudEnd(net.minecraft.server.level.ServerLevel level, CallbackInfo ci) {
        McProducers.cloudEnd((net.minecraft.world.entity.AreaEffectCloud) (Object) this);
    }
}
