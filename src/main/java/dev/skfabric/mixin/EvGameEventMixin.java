package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(ServerLevel.class)
public abstract class EvGameEventMixin {
    @Inject(method = "gameEvent", at = @At("HEAD"), require = 0)
    private void skfabric$gameEvent(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> event, net.minecraft.world.phys.Vec3 pos, net.minecraft.world.level.gameevent.GameEvent.Context ctx, CallbackInfo ci) {
        if (!Bus.has("game event")) return;
        McHooks.fireAt("game event", (ServerLevel) (Object) this, BlockPos.containing(pos), "game-event", event.unwrapKey().map(k -> k.identifier().getPath()).orElse(""), "entity", ctx.sourceEntity());
    }
}
