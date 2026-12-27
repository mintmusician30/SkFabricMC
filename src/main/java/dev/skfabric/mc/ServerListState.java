package dev.skfabric.mc;

import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.players.NameAndId;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Which players are hidden from the multiplayer server list (player count and hover sample). In memory only; scripts re-apply on load. */
public final class ServerListState {
    private ServerListState() {}
    private static final Set<UUID> HIDDEN = ConcurrentHashMap.newKeySet();
    private static volatile boolean hideAll;

    public static void hide(UUID id) { HIDDEN.add(id); }
    public static void show(UUID id) { HIDDEN.remove(id); }
    public static void hideAll(boolean on) { hideAll = on; }
    public static boolean isHidden(UUID id) { return hideAll || HIDDEN.contains(id); }
    public static void reset() { HIDDEN.clear(); hideAll = false; }

    /** Returns the players block to send: unchanged when nothing is hidden. */
    public static ServerStatus.Players apply(ServerStatus.Players in) {
        if (in == null || (!hideAll && HIDDEN.isEmpty())) return in;
        if (hideAll) return new ServerStatus.Players(in.max(), 0, List.of());
        List<NameAndId> kept = new ArrayList<>();
        for (NameAndId n : in.sample()) if (!HIDDEN.contains(n.id())) kept.add(n);
        int hiddenOnline = 0;
        var server = Mc.server;
        if (server != null) for (var p : server.getPlayerList().getPlayers()) if (HIDDEN.contains(p.getUUID())) hiddenOnline++;
        return new ServerStatus.Players(in.max(), Math.max(0, in.online() - hiddenOnline), kept);
    }
}
