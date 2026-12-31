package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

/**
 * `send resource pack to %players%:` with entries url, hash (sha1, optional), required/force (default false), prompt, id (uuid; default derived from the url).
 * Compiled against 26.3; not run in game.
 */
public final class ResourcePackSection {
    private ResourcePackSection() {}

    public static void register() {
        EntrySections.register("send [the] resource pack to %players%", (c, a, e) -> {
            String url = e.str("url", c, ""); if (url.isEmpty()) throw new SkriptException("send resource pack needs a 'url' entry");
            String hash = e.str("hash", c, "");
            if (!hash.isEmpty() && !hash.matches("[0-9a-fA-F]{40}")) throw new SkriptException("The resource pack 'hash' must be a 40 character sha1 hex string");
            boolean required = e.bool("required", c, e.bool("force", c, false));
            Object p = e.one("prompt", c);
            UUID id = e.expr("id") == null ? UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8)) : UUID.fromString(e.str("id", c, ""));
            var pkt = new ClientboundResourcePackPushPacket(id, url, hash.toLowerCase(java.util.Locale.ROOT), required, p == null ? Optional.empty() : Optional.of(Mc.text(Types.str(p))));
            for (ServerPlayer pl : Mc.players(a[0], c)) pl.connection.send(pkt);
        });
        EntrySections.alias("send [the] resource pack to %players%", "send [a[n]] resource pack[s] to %audience/playerconnection%");
    }
}
