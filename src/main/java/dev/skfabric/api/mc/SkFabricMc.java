package dev.skfabric.api.mc;

import dev.skfabric.api.Args;

import dev.skfabric.mc.Mc;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * Minecraft-side conveniences for addon handlers. Kept apart from {@link dev.skfabric.api.Args} so the rest of the API stays free of
 * Minecraft types and can be unit-tested without a server. Everything here must be called on the server thread.
 */
public final class SkFabricMc {
    private SkFabricMc() {}

    /** The running server, or null before startup / after shutdown. */
    public static MinecraftServer server() { return Mc.server; }
    public static List<ServerPlayer> onlinePlayers() { return Mc.online(); }

    public static List<ServerPlayer> players(Args a, int i) { return a.of(i, ServerPlayer.class); }
    public static List<Entity> entities(Args a, int i) { return a.of(i, Entity.class); }
    public static List<LivingEntity> livingEntities(Args a, int i) { return a.of(i, LivingEntity.class); }

    /** Sends a plain-text chat message. */
    public static void message(ServerPlayer player, String text) { player.sendSystemMessage(Component.literal(text)); }

    /** Runs a task on the next server tick (safe to call from other threads). No-op when no server is running. */
    public static void runOnServer(Runnable task) { MinecraftServer s = Mc.server; if (s != null) s.execute(task); }
}
