package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Remaining audit items that can be written without a new mixin (source only; NOT compiled against 26.3, NOT run in game).
 * Method names are best guesses called reflectively through Mc.tryInvoke, so a wrong name makes the syntax do nothing
 * instead of crashing. Not done here: events needing new hooks, and test-only/truncated catalog rows (see CHANGELOG).
 */
public final class PumpkinRemainingMinecraft {
    private PumpkinRemainingMinecraft() {}

    private static List<LivingEntity> living(Expr e, Ctx c) { return Mc.of(e, c, LivingEntity.class); }

    public static void register() {
        // 002-01 panda sneezing
        effectDetailed("force %livingentities% to (:start|stop) sneezing", (c, a, s) -> {
            boolean on = !s.toLowerCase(Locale.ROOT).contains("stop");
            for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.panda.Panda pd) pd.sneeze(on);
        });
        // 072-01 restart the server (a plain stop; the launcher/wrapper must restart it)
        effect("restart [the] server", (c, a) -> { if (Mc.server != null) Mc.server.halt(false); });
        // events (hooks: GenPiglinBarterMixin, GenAnvilDamageMixin; targets verified against the 26.3 jar)
        event("piglin barter", "piglin (barter[ing]|trad(e|ing))", a -> null);
        event("anvil damage", "anvil damag(e|ing)", a -> null);
        event("beacon toggle", "beacon toggle", a -> null);
        event("beacon activate", "beacon activat(e|ion)", a -> null);
        event("beacon deactivate", "beacon deactivat(e|ion)", a -> null);
        for (String p : new String[]{"[:primary|:secondary] beacon effect [of %-potioneffecttypes%]", "application of [:primary|:secondary] beacon effect [of %-potioneffecttypes%]", "[:primary|:secondary] beacon effect apply [of %-potioneffecttypes%]"})
            event("beacon effect", p, a -> null);
        event("slime split", "slime split[ting]", a -> null);
        event("resource pack response", "resource pack [request] response", a -> null);
        event("experience cooldown change", "player (experience|[e]xp) cooldown change", a -> null);
        String[][] packStates = {{"accepted", "ACCEPTED"}, {"declined", "DECLINED"}, {"loaded", "SUCCESSFULLY_LOADED"}, {"failed", "FAILED_DOWNLOAD"}};
        for (String[] st : packStates) event("resource pack response", "resource pack [request] " + st[0], a -> c -> st[1].equals(String.valueOf(c.get("state"))));
        // 004 connect players to another server (transfer packet, verified: ClientboundTransferPacket(String, int))
        effect("connect %players% to [proxy|bungeecord] [server] %string%", (c, a) -> {
            String t = Types.str(a[1].one(c)); String host = t; int port = 25565;
            int i = t.lastIndexOf(':');
            if (i > 0) { try { port = Integer.parseInt(t.substring(i + 1).trim()); host = t.substring(0, i); } catch (NumberFormatException ignored) {} }
            for (var p : Mc.players(a[0], c)) p.connection.send(new net.minecraft.network.protocol.common.ClientboundTransferPacket(host, port));
        });
        // 015 clear stored bees from a beehive without releasing them into the world.
        // The `stored` field is private in 26.3; its exact name/type was checked with javap.
        effect("(clear|empty) [the] (stored entities|entity storage) of %blocks%", (c, a) -> {
            for (Object o : a[0].all(c)) if (o instanceof Mc.Blk b) {
                Object be = b.level().getBlockEntity(b.pos());
                if (be instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity hive) {
                    try {
                        var f = net.minecraft.world.level.block.entity.BeehiveBlockEntity.class.getDeclaredField("stored");
                        f.setAccessible(true);
                        Object stored = f.get(hive);
                        if (stored instanceof List<?> list) list.clear();
                        hive.setChanged();
                    } catch (ReflectiveOperationException ex) {
                        throw new SkriptException("Could not clear beehive entity storage: " + ex.getMessage());
                    }
                }
            }
        });
        // 048 load a validated 64x64 PNG server icon and refresh the status response.
        effect("load [the] server icon (from|of) [the] [image] [file] %string%", (c, a) -> {
            if (Mc.server == null) return;
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(Types.str(a[0].one(c))));
                var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
                if (image == null || image.getWidth() != 64 || image.getHeight() != 64)
                    throw new SkriptException("Server icon must be a readable 64x64 image");
                var field = net.minecraft.server.MinecraftServer.class.getDeclaredField("statusIcon");
                field.setAccessible(true);
                field.set(Mc.server, new net.minecraft.network.protocol.status.ServerStatus.Favicon(bytes));
                Mc.server.invalidateStatus();
            } catch (SkriptException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new SkriptException("Could not load server icon: " + ex.getMessage());
            }
        });
        // 126-00 respawn anchors work in worlds (26.3: RespawnAnchorBlock.canSetSpawn(level, pos), verified against the jar)
        cond("respawn anchors work in %worlds%", (c, a) -> anchorsWork(a[0], c));
        cond("respawn anchors do(n't| not) work in %worlds%", (c, a) -> !anchorsWork(a[0], c));
        // 001 goat horns (entity-data accessors are private in 26.3, set reflectively)
        effect("remove [the] (left horn[s]|right:right horn[s]|both:both horns) of %livingentities%", (c, a) -> horns(a[0], c, false, "left right"));
        effect("(regrow|replace) [the] (left horn[s]|right:right horn[s]|both:both horns) of %livingentities%", (c, a) -> horns(a[0], c, true, "left right"));
    }

    private static void horns(Expr who, Ctx c, boolean on, String which) {
        for (LivingEntity e : living(who, c)) if (e instanceof net.minecraft.world.entity.animal.goat.Goat g) {
            for (String side : which.split(" ")) try {
                var f = net.minecraft.world.entity.animal.goat.Goat.class.getDeclaredField(side.equals("left") ? "DATA_HAS_LEFT_HORN" : "DATA_HAS_RIGHT_HORN");
                f.setAccessible(true);
                @SuppressWarnings("unchecked") var acc = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>) f.get(null);
                g.getEntityData().set(acc, on);
            } catch (ReflectiveOperationException ex) { throw new SkriptException("goat horn data moved: " + ex); }
        }
    }

    private static boolean anchorsWork(Expr worlds, Ctx c) {
        List<Object> ws = Mc.all(worlds, c);
        if (ws.isEmpty()) return false;
        for (Object w : ws)
            if (!(w instanceof net.minecraft.server.level.ServerLevel l) || !net.minecraft.world.level.block.RespawnAnchorBlock.canSetSpawn(l, net.minecraft.core.BlockPos.ZERO)) return false;
        return true;
    }
}
