package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.*;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/**
 * Minecraft-layer syntax from the Skript/SkBee gap list: location yaw/pitch, MOTD forms, broadcast message, text-component
 * send/broadcast/title/action bar (component text is &-code text here, turned into a chat Component with {@link Mc#text}),
 * give-or-drop, forcing players to drop their held item, stop using active item, average tick time and distance sorting.
 */
public final class ExtraMinecraftSyntax {
    private ExtraMinecraftSyntax() {}

    private static Loc withRot(Object o, Float yaw, Float pitch) {
        Loc l = Mc.locOf(o);
        if (l == null) throw new SkriptException("Expected a location");
        return new Loc(l.level(), l.x(), l.y(), l.z(), yaw == null ? l.yaw() : yaw, pitch == null ? l.pitch() : pitch);
    }

    public static void register() {
        // ---- locations
        expr("%locations% with [a[n]] yaw [of] %number%", a -> c -> { List<Object> o = new ArrayList<>(); for (Object l : a[0].all(c)) o.add(withRot(l, (float) Mc.num(a[1], c, 0), null)); return o; });
        expr("%locations% with [a[n]] pitch [of] %number%", a -> c -> { List<Object> o = new ArrayList<>(); for (Object l : a[0].all(c)) o.add(withRot(l, null, (float) Mc.num(a[1], c, 0))); return o; });
        expr("%locations% with [a[n]] yaw [of] %number% and [a[n]] pitch [of] %number%", a -> c -> { List<Object> o = new ArrayList<>(); for (Object l : a[0].all(c)) o.add(withRot(l, (float) Mc.num(a[1], c, 0), (float) Mc.num(a[2], c, 0))); return o; });

        // ---- server text
        expr("[the] default (MOTD|message of [the] day)", a -> Expr.fn(c -> Mc.server.getMotd()));
        expr("[the] (shown|displayed) (MOTD|message of [the] day)", a -> Expr.fn(c -> c.get("motd") != null ? Types.str(c.get("motd")) : Mc.server.getMotd()));
        expr("[the] (MOTD|message of [the] day)", a -> Expr.fn(c -> c.get("motd") != null ? Types.str(c.get("motd")) : Mc.server.getMotd()));
        expr("[the] broadcast(-|[ed] )message", a -> Expr.fn(c -> c.get("message")));
        expr("[the] average tick time", a -> Expr.fn(c -> Mc.server.getAverageTickTimeNanos() / 1_000_000.0));

        // ---- text components
        effect("send [text] component[s] %objects%[ to %objects%]", (c, a) -> {
            Component t = Mc.text(Types.join(a[0].all(c)));
            for (Object o : Mc.targets(a[1], c)) Mc.send(o, t);
        });
        effect("send action[ ]bar component[s] %objects%[ to %objects%]", (c, a) -> {
            Component t = Mc.text(Types.join(a[0].all(c)));
            for (Object o : Mc.targets(a[1], c)) if (o instanceof ServerPlayer p) p.connection.send(new ClientboundSetActionBarTextPacket(t));
        });
        effect("send title component %object%[ with subtitle [component] %object%][ to %objects%][ for %timespan%]", (c, a) -> {
            int stay = a[3] == null ? 70 : (int) Mc.ticksOf(a[3].one(c), 0);
            for (Object o : Mc.targets(a[2], c)) {
                if (!(o instanceof ServerPlayer p)) continue;
                p.connection.send(new ClientboundSetTitlesAnimationPacket(10, stay, 20));
                if (a[1] != null) p.connection.send(new ClientboundSetSubtitleTextPacket(Mc.text(Types.str(a[1].one(c)))));
                p.connection.send(new ClientboundSetTitleTextPacket(Mc.text(Types.str(a[0].one(c)))));
            }
        });
        effect("broadcast [text] component[s] %objects%", (c, a) -> {
            Component t = Mc.text(Types.join(a[0].all(c)));
            Mc.server.getPlayerList().broadcastSystemMessage(t, false);
            Mc.server.sendSystemMessage(t);
        });

        // ---- players / entities
        effect("give or drop %itemtypes% to %players%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[1], c)) for (Object o : a[0].all(c)) {
                ItemStack s = Mc.stackOf(o);
                if (!s.isEmpty()) Mc.giveOrDrop(p, s.copy());
            }
        });
        effect("(make|force) %players% [to] drop all of [their] held item[s]", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) {
                ItemStack held = p.getMainHandItem();
                if (held.isEmpty()) continue;
                ItemStack all = held.copy();
                held.shrink(held.getCount());
                p.drop(all, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        });
        effect("(make|force) %players% [to] drop [their] held item[s]", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) {
                ItemStack held = p.getMainHandItem();
                if (held.isEmpty()) continue;
                ItemStack one = held.copy(); one.setCount(1);
                held.shrink(1);
                p.drop(one, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        });
        effect("make %livingentities% stop using active item", (c, a) -> { for (LivingEntity e : Mc.of(a[0], c, LivingEntity.class)) e.stopUsingItem(); });
        expr("%entities% sorted by distance from %location%", a -> c -> {
            Loc l = Mc.needLoc(a[1], c);
            List<Entity> es = new ArrayList<>(Mc.entities(a[0], c));
            es.sort(Comparator.comparingDouble(e -> e.distanceToSqr(l.x(), l.y(), l.z())));
            return new ArrayList<Object>(es);
        });

        // ---- players, worlds, blocks (second group)
        expr("[the] idle (time|duration) of %players%", a -> c -> { List<Object> o = new ArrayList<>(); for (ServerPlayer p : Mc.players(a[0], c)) o.add(new Types.Timespan(Math.max(0, net.minecraft.util.Util.getMillis() - p.getLastActionTime()) / 50)); return o; });
        expr("[the] min[imum] height of %worlds%", a -> c -> { List<Object> o = new ArrayList<>(); for (Object w : a[0].all(c)) if (w instanceof ServerLevel l) o.add((double) l.getMinY()); return o; });
        expr("[the] max[imum] height of %worlds%", a -> c -> { List<Object> o = new ArrayList<>(); for (Object w : a[0].all(c)) if (w instanceof ServerLevel l) o.add((double) l.getMaxY()); return o; });
        expr("[the] minecraft entity type of %entities%", a -> c -> { List<Object> o = new ArrayList<>(); for (Entity e : Mc.entities(a[0], c)) o.add(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()); return o; });
        expr("[the] pose of %entities%", a -> c -> { List<Object> o = new ArrayList<>(); for (Entity e : Mc.entities(a[0], c)) o.add(e.getPose().name().toLowerCase(Locale.ROOT)); return o; });
        effect("random[ly] tick %blocks%", (c, a) -> {
            for (Object o : a[0].all(c)) if (o instanceof Mc.Blk b) b.level().getBlockState(b.pos()).randomTick(b.level(), b.pos(), b.level().getRandom());
        });
        effect("make %players% break %blocks%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) for (Object o : a[1].all(c)) if (o instanceof Mc.Blk b) p.gameMode.destroyBlock(b.pos());
        });
        effect("show demo screen to %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.DEMO_EVENT, 0.0F)); });
        effect("remove all resource packs from %players%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket(Optional.empty()));
        });
        effect("disconnect %players%[ due to %object%]", (c, a) -> {
            Component r = Mc.text(a[1] == null ? "Disconnected" : Types.str(a[1].one(c)));
            for (ServerPlayer p : Mc.players(a[0], c)) p.connection.disconnect(r);
        });
        effect("dispatch %object% command %string%", (c, a) -> {
            Object who = a[0].one(c);
            if (who != Mc.CONSOLE && !(who instanceof ServerPlayer)) throw new SkriptException("Expected a player or the console");
            Mc.runCommand(who, Types.str(a[1].one(c)));
        });
    }
}
