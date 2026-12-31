package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/** Batch 20: pattern forms missing from earlier batches (PvP, item cooldown, visibility). Compiled against the real 26.3 server jar. */
public final class PumpkinBatch20Minecraft {
    private PumpkinBatch20Minecraft() {}

    private static boolean pvp(boolean expected) { return Mc.server != null && Mc.server.getGameRules().get(GameRules.PVP) == expected; }

    private static boolean cooldown(Ctx c, Expr[] a, boolean expected) {
        List<ServerPlayer> players = Mc.of(a[0], c, ServerPlayer.class);
        List<Object> items = a[1].all(c);
        if (players.isEmpty() || items.isEmpty()) return false;
        for (ServerPlayer p : players) for (Object o : items) {
            ItemStack s = Mc.stackOf(o);
            if ((!s.isEmpty() && p.getCooldowns().isOnCooldown(s)) != expected) return false;
        }
        return true;
    }

    private static boolean canSee(Ctx c, Expr[] a, boolean expected) {
        List<ServerPlayer> viewers = Mc.of(a[0], c, ServerPlayer.class); List<Entity> es = Mc.entities(a[1], c);
        if (viewers.isEmpty() || es.isEmpty()) return false;
        for (ServerPlayer v : viewers) for (Entity e : es) if (!e.isInvisibleTo(v) != expected) return false;
        return true;
    }

    private static String norm(Object o) { return String.valueOf(o).toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""); }
    private static boolean anyNorm(Expr spec, Ctx c, Object value) {
        String v = norm(value);
        for (Object o : spec.all(c)) { String n = norm(o); if (!n.isEmpty() && (v.contains(n) || n.contains(v))) return true; }
        return false;
    }
    private static java.util.function.Predicate<Ctx> blockIs(Expr spec) { return spec == null ? null : c -> Mc.itemMatches(c.get("block"), spec.all(c)); }
    private static java.util.function.Predicate<Ctx> treeIs(Expr spec) {
        return spec == null ? null : c -> {
            Object b = c.get("block");
            String id = b instanceof Mc.Blk blk ? net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(blk.state().getBlock()).getPath() : "";
            for (Object t : spec.all(c)) if (id.startsWith(Types.str(t).toLowerCase(Locale.ROOT))) return true;
            return false;
        };
    }
    private static java.util.function.Predicate<Ctx> either(Expr tree, Expr block) { return tree != null ? treeIs(tree) : blockIs(block); }

    public static void register() {
        // 374-01 vehicle collision (hook: GenVehicleCollisionMixin)
        event("vehicle entity collision", "vehicle collision [(with|of) [a[n]] %-itemtypes/blockdatas/entitydatas%]", a -> null);
        // 389-01 entity transform
        event("entity transform", "(entit(y|ies)|%*-entitydatas%) transform[ing] [due to %-transformreasons%]", a -> a[0] == null ? null : c -> Mc.entityMatches(c.get("entity"), a[0].all(c)));
        // 402 beacon effects (hook: GenBeaconEffectMixin) and 496-03
        for (String p : new String[]{"[primary|secondary] beacon effect [of %-potioneffecttypes%]", "application of [primary|secondary] beacon effect [of %-potioneffecttypes%]", "[primary|secondary] beacon effect apply [of %-potioneffecttypes%]"})
            event("beacon effect", p, a -> a[0] == null ? null : c -> anyNorm(a[0], c, c.get("primary")) || anyNorm(a[0], c, c.get("secondary")));
        event("beacon change effect", "player change beacon effect", a -> null);
        // 527-02 resource pack state, 532-01 weather, 525-02 command list, 515-02 item despawn
        event("resource pack response", "resource pack [request] %resourcepackstates%", a -> c -> anyNorm(a[0], c, c.get("state")));
        event("weather change", "weather change to %-weathertypes%", a -> a[0] == null ? null : c -> anyNorm(a[0], c, c.get("weather")));
        event("send commands list", "[server] command list send", a -> null);
        event("item despawn", "[item[ ][stack]] despawn[ing] [[of] %-itemtypes%]", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("item"), a[0].all(c)));
        // 403 tree / block growth (hook: sapling growth)
        event("tree grow", "grow[th] [of (1:%-treetypes%|2:%-itemtypes/blockdatas%)]", a -> either(a[0], a[1]));
        event("tree grow", "grow[th] [in]to (1:%treetypes%|2:%itemtypes/blockdatas%)", a -> either(a[0], null));
        event("tree grow", "grow[th] from %itemtypes/blockdatas% [in]to (1:%treetypes%|2:%itemtypes/blockdatas%)", a -> blockIs(a[0]));
        effectDetailed("make %livingentities% (start sneezing|sneeze|stop sneezing)", (c, a, src) -> {
            boolean stop = src.contains("stop");
            for (net.minecraft.world.entity.LivingEntity e : Mc.of(a[0], c, net.minecraft.world.entity.LivingEntity.class)) if (e instanceof net.minecraft.world.entity.animal.panda.Panda p) p.sneeze(!stop);
        });
        cond("(is PvP|PvP is) enabled [in %worlds%]", (c, a) -> pvp(true));
        cond("(is PvP|PvP is) disabled [in %worlds%]", (c, a) -> pvp(false));
        cond("%players% (has|have) %itemtypes% on [(item|a[n])] cooldown", (c, a) -> cooldown(c, a, true));
        cond("%players% (doesn't|does not|do not|don't) have %itemtypes% on [(item|a[n])] cooldown", (c, a) -> cooldown(c, a, false));
        cond("%players% (doesn't|does not|do not|don't) have [([a[n]] item|a[n])] cooldown (on|for) %itemtypes%", (c, a) -> cooldown(c, a, false));
        cond("%players% can see %entities%", (c, a) -> canSee(c, a, true));
        cond("%players% can('t| not) see %entities%", (c, a) -> canSee(c, a, false));
    }
}
