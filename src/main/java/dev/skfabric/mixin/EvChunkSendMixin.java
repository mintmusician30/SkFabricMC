package dev.skfabric.mixin;

import dev.skfabric.engine.Bus;
import dev.skfabric.mc.McHooks;
import dev.skfabric.mc.Mc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/** Event hook (build19). require = 0: a renamed method is skipped instead of crashing startup. Target names and descriptors verified with javap against 26.3; not run in game. */
@Mixin(PlayerChunkSender.class)
public abstract class EvChunkSendMixin {
    @Inject(method = "sendChunk", at = @At("HEAD"), require = 0)
    private static void skfabric$send(net.minecraft.server.network.ServerGamePacketListenerImpl listener, net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.LevelChunk chunk, CallbackInfo ci) {
        McHooks.fire("player chunk send", listener.player, "chunk-x", (double) chunk.getPos().x(), "chunk-z", (double) chunk.getPos().z());
    }
    @Inject(method = "dropChunk", at = @At("HEAD"), require = 0)
    private void skfabric$drop(net.minecraft.server.level.ServerPlayer player, net.minecraft.world.level.ChunkPos pos, CallbackInfo ci) {
        McHooks.fire("player chunk unload", player, "chunk-x", (double) pos.x(), "chunk-z", (double) pos.z());
    }
}
