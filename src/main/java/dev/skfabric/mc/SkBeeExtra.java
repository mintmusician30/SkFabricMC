package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SkBee-style boss bars, advancements and ray tracing on vanilla 26.3 APIs.
 * Status: source implemented only (signatures checked with javap; not compiled, not tested, not run in game).
 * Boss bars are held in memory and are NOT persisted across restarts (SkFabric's persistent bars are separate: `bossbar`).
 */
public final class SkBeeExtra {
    private SkBeeExtra() {}
    private static final Map<String, ServerBossEvent> BARS = new ConcurrentHashMap<>();
    private static final Map<String, String> BARS_OWNER = new ConcurrentHashMap<>();

    static String barKey(String id) {
        String s = id == null ? "" : id.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (s.startsWith("skfabric:")) s = s.substring("skfabric:".length());
        return s;
    }
    static ServerBossEvent findBar(Object o) {
        if (o instanceof ServerBossEvent b) return b;
        if (o instanceof String s) {
            ServerBossEvent b = BARS.get(barKey(s));
            if (b != null) return b;
            Identifier id = Mc.id(s.contains(":") ? s : "skfabric:" + s);
            return id == null ? null : BARS.get(barKey(id.toString()));
        }
        return null;
    }
    static ServerBossEvent newBar(String id, Component title, String owner) {
        String key = id == null || id.isBlank() ? "skfabric:bar_" + UUID.randomUUID().toString().replace("-", "") : barKey(id);
        ServerBossEvent old = BARS.remove(key);
        if (old != null) { try { old.removeAllPlayers(); old.setVisible(false); } catch (RuntimeException ignored) {} }
        ServerBossEvent b = new ServerBossEvent(UUID.randomUUID(), title, BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        BARS.put(key, b);
        if (owner != null) BARS_OWNER.put(key, owner);
        return b;
    }
    static List<Object> allBars() { return new ArrayList<Object>(BARS.values()); }
    private static ServerBossEvent bar(String id) {
        ServerBossEvent b = findBar(id);
        if (b == null) throw new SkriptException("Unknown boss bar '" + id + "' (create it first)");
        return b;
    }
    private static BossEvent.BossBarColor color(String s) {
        try { return BossEvent.BossBarColor.valueOf(s.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { throw new SkriptException("Unknown boss bar color '" + s + "' (pink, blue, red, green, yellow, purple, white)"); }
    }
    private static BossEvent.BossBarOverlay style(String s) {
        String n = s.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        if (n.equals("SOLID")) n = "PROGRESS";
        try { return BossEvent.BossBarOverlay.valueOf(n); }
        catch (IllegalArgumentException e) { throw new SkriptException("Unknown boss bar style '" + s + "' (solid, notched_6, notched_10, notched_12, notched_20)"); }
    }
    private static AdvancementHolder adv(String id) {
        if (Mc.server == null) throw new SkriptException("Server not running");
        Identifier key = Identifier.parse(id.contains(":") ? id : "minecraft:" + id);
        AdvancementHolder h = Mc.server.getAdvancements().get(key);
        if (h == null) throw new SkriptException("Unknown advancement '" + key + "'");
        return h;
    }

    /** Clears script-created boss bars on reload so re-running `create boss bar` does not fail as a duplicate. */
    public static void reset() {
        for (ServerBossEvent b : BARS.values()) { try { b.removeAllPlayers(); b.setVisible(false); } catch (RuntimeException ignored) {} }
        BARS.clear();
        BARS_OWNER.clear();
    }

    /** Clears boss bars created by one script, for `/sk reload <file>`. */
    public static void resetScript(String script) {
        for (var it = BARS.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            if (!script.equals(BARS_OWNER.get(e.getKey()))) continue;
            try { e.getValue().removeAllPlayers(); e.getValue().setVisible(false); } catch (RuntimeException ignored) {}
            BARS_OWNER.remove(e.getKey());
            it.remove();
        }
    }

    private static Expr selfExpr() {
        return Expr.fn(cc -> { Object p = cc.get("player"); return p == null ? List.of() : Types.list(p); });
    }
    private static void addPlayersToBars(Ctx c, Expr[] a) { addPlayersToBars(c, a[0], a[1]); }
    private static void addSelfToBars(Ctx c, Expr[] a) { addPlayersToBars(c, selfExpr(), a[0]); }
    private static void removePlayersFromBars(Ctx c, Expr[] a) { removePlayersFromBars(c, a[0], a[1]); }
    private static void removeSelfFromBars(Ctx c, Expr[] a) { removePlayersFromBars(c, selfExpr(), a[0]); }
    private static void addPlayersToBars(Ctx c, Expr players, Expr bars) {
        List<Object> targets = bars.all(c);
        if (targets.stream().noneMatch(o -> findBar(o) != null)) {
            if (bars.changeable()) { bars.change(c, Expr.Mode.ADD, players.all(c)); return; }
            throw new SkriptException("Unknown boss bar '" + (targets.isEmpty() ? "<none>" : Types.str(targets.get(0))) + "' (create it first)");
        }
        for (Object o : targets) { ServerBossEvent b = findBar(o); if (b == null) throw new SkriptException("Unknown boss bar '" + Types.str(o) + "' (create it first)"); for (ServerPlayer p : Mc.players(players, c)) b.addPlayer(p); }
    }
    private static void removePlayersFromBars(Ctx c, Expr players, Expr bars) {
        List<Object> targets = bars.all(c);
        if (targets.stream().noneMatch(o -> findBar(o) != null)) {
            if (bars.changeable()) { bars.change(c, Expr.Mode.REMOVE, players.all(c)); return; }
            return;
        }
        for (Object o : targets) { ServerBossEvent b = findBar(o); if (b == null) continue; for (ServerPlayer p : Mc.players(players, c)) b.removePlayer(p); }
    }

    public static void register() {
        // boss bar properties and type resolver (the property patterns already exist)
        Types.resolver("bossbar|bossbars", t -> findBar(t));
        Props.def("boss bar title|bar title|bossbar title", o -> o instanceof ServerBossEvent b ? b.getName().getString() : null,
                (o, v) -> { if (o instanceof ServerBossEvent b && v != null) b.setName(Mc.text(Types.str(v))); });
        Props.def("boss bar color|boss bar colour|bar color|bar colour|bossbar color|bossbar colour", o -> o instanceof ServerBossEvent b ? b.getColor().name().toLowerCase(Locale.ROOT) : null,
                (o, v) -> { if (o instanceof ServerBossEvent b && v != null) b.setColor(color(Types.str(v))); });
        Props.def("boss bar style|bar style|bossbar style", o -> o instanceof ServerBossEvent b ? (b.getOverlay() == BossEvent.BossBarOverlay.PROGRESS ? "solid" : b.getOverlay().name().toLowerCase(Locale.ROOT)) : null,
                (o, v) -> { if (o instanceof ServerBossEvent b && v != null) b.setOverlay(style(Types.str(v))); });
        Props.def("boss bar progress|bar progress|bossbar progress", o -> o instanceof ServerBossEvent b ? (Object) (double) (b.getProgress() * 100f) : null,
                (o, v) -> { if (o instanceof ServerBossEvent b && v != null) { double p = Types.toNum(v); if (p > 1) p /= 100d; b.setProgress((float) Math.max(0, Math.min(1, p))); } });
        Props.def("boss bar visibility|bar visibility|bossbar visibility|visibility", o -> o instanceof ServerBossEvent b ? (Object) b.isVisible() : null,
                (o, v) -> { if (o instanceof ServerBossEvent b && v != null) b.setVisible(Types.truthy(v)); });
        Props.def("boss bar players|bar players|bossbar players", o -> o instanceof ServerBossEvent b ? new ArrayList<Object>(b.getPlayers()) : null, null);
        // ---------------------------------------------------------- boss bars
        Syntax.effect("create [a[n]] [new] boss bar %string% (titled|with title) %string%", (c, a) -> {
            String id = barKey(Types.str(a[0].one(c)));
            if (BARS.containsKey(id)) throw new SkriptException("Boss bar '" + id + "' already exists");
            newBar(id, Mc.text(Types.str(a[1].one(c))), c.script);
        });
        Syntax.effect("(delete|remove) boss[ ]bar %string%", (c, a) -> {
            String raw = Types.str(a[0].one(c));
            String key = barKey(raw);
            ServerBossEvent b = BARS.remove(key);
            if (b == null) return;
            BARS_OWNER.remove(key);
            try { b.removeAllPlayers(); b.setVisible(false); } catch (RuntimeException ignored) {}
        });
        Syntax.effect("set boss bar %string% (title|name) to %string%", (c, a) -> bar(Types.str(a[0].one(c))).setName(Mc.text(Types.str(a[1].one(c)))));
        Syntax.effect("set boss bar %string% progress to %number%", (c, a) -> {
            double p = Types.toNum(a[1].one(c));
            if (p < 0 || p > 100) throw new SkriptException("Boss bar progress must be between 0 and 100");
            bar(Types.str(a[0].one(c))).setProgress((float) (p / 100d));
        });
        Syntax.effect("set boss bar %string% color to %string%", (c, a) -> bar(Types.str(a[0].one(c))).setColor(color(Types.str(a[1].one(c)))));
        Syntax.effect("set boss bar %string% style to %string%", (c, a) -> bar(Types.str(a[0].one(c))).setOverlay(style(Types.str(a[1].one(c)))));
        Syntax.effect("add %players% to boss bar %string%", (c, a) -> { ServerBossEvent b = bar(Types.str(a[1].one(c))); for (ServerPlayer p : Mc.players(a[0], c)) b.addPlayer(p); });
        Syntax.effect("remove %players% from boss bar %string%", (c, a) -> { ServerBossEvent b = bar(Types.str(a[1].one(c))); for (ServerPlayer p : Mc.players(a[0], c)) b.removePlayer(p); });
        Syntax.effect("add %players% to %bossbars%", SkBeeExtra::addPlayersToBars);
        Syntax.effect("add player[s] to %bossbars%", SkBeeExtra::addSelfToBars);
        Syntax.effect("remove %players% from %bossbars%", SkBeeExtra::removePlayersFromBars);
        Syntax.effect("remove player[s] from %bossbars%", SkBeeExtra::removeSelfFromBars);
        Syntax.effect("show boss bar %string%", (c, a) -> bar(Types.str(a[0].one(c))).setVisible(true));
        Syntax.effect("hide boss bar %string%", (c, a) -> bar(Types.str(a[0].one(c))).setVisible(false));
        Syntax.cond("boss bar %string% exists", (c, a) -> findBar(Types.str(a[0].one(c))) != null);
        Syntax.expr("progress of boss bar %string%", a -> Expr.fn(c -> (double) (bar(Types.str(a[0].one(c))).getProgress() * 100f)));
        Syntax.expr("players of boss bar %string%", a -> Expr.fn(c -> new ArrayList<Object>(bar(Types.str(a[0].one(c))).getPlayers())));
        Syntax.expr("[the] boss[ ]bar[s] (from|with) [the] (id|key)[s] %strings%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { ServerBossEvent b = findBar(Types.str(o)); if (b != null) out.add(b); }
            return out;
        }));

        // ---------------------------------------------------------- advancements
        Syntax.effect("grant advancement %string% to %players%", (c, a) -> {
            AdvancementHolder h = adv(Types.str(a[0].one(c)));
            for (ServerPlayer p : Mc.players(a[1], c)) for (String crit : new ArrayList<String>(toList(p.getAdvancements().getOrStartProgress(h).getRemainingCriteria()))) p.getAdvancements().award(h, crit);
        });
        Syntax.effect("revoke advancement %string% from %players%", (c, a) -> {
            AdvancementHolder h = adv(Types.str(a[0].one(c)));
            for (ServerPlayer p : Mc.players(a[1], c)) for (String crit : new ArrayList<String>(toList(p.getAdvancements().getOrStartProgress(h).getCompletedCriteria()))) p.getAdvancements().revoke(h, crit);
        });
        Syntax.effect("grant criterion %string% of advancement %string% to %players%", (c, a) -> {
            AdvancementHolder h = adv(Types.str(a[1].one(c))); String crit = Types.str(a[0].one(c));
            if (!h.value().criteria().containsKey(crit)) throw new SkriptException("Advancement '" + h.id() + "' has no criterion '" + crit + "'");
            for (ServerPlayer p : Mc.players(a[2], c)) p.getAdvancements().award(h, crit);
        });
        Syntax.effect("revoke criterion %string% of advancement %string% from %players%", (c, a) -> {
            AdvancementHolder h = adv(Types.str(a[1].one(c))); String crit = Types.str(a[0].one(c));
            if (!h.value().criteria().containsKey(crit)) throw new SkriptException("Advancement '" + h.id() + "' has no criterion '" + crit + "'");
            for (ServerPlayer p : Mc.players(a[2], c)) p.getAdvancements().revoke(h, crit);
        });
        Syntax.cond("%player% (has|have) completed advancement %string%", (c, a) -> {
            AdvancementHolder h = adv(Types.str(a[1].one(c)));
            List<ServerPlayer> ps = Mc.players(a[0], c);
            return !ps.isEmpty() && ps.get(0).getAdvancements().getOrStartProgress(h).isDone();
        });
        Syntax.expr("advancement progress of %string% for %player%", a -> Expr.fn(c -> {
            List<ServerPlayer> ps = Mc.players(a[1], c); if (ps.isEmpty()) return null;
            AdvancementProgress pr = ps.get(0).getAdvancements().getOrStartProgress(adv(Types.str(a[0].one(c))));
            return (double) (pr.getPercent() * 100f);
        }));
        Syntax.expr("remaining criteria of advancement %string% for %player%", a -> crit(a, true));
        Syntax.expr("completed criteria of advancement %string% for %player%", a -> crit(a, false));
        Syntax.expr("all advancement (ids|keys)", a -> Expr.fn(c -> {
            if (Mc.server == null) return List.of();
            List<Object> out = new ArrayList<>();
            for (AdvancementHolder h : Mc.server.getAdvancements().getAllAdvancements()) out.add(h.id().toString());
            return out;
        }));

        // ---------------------------------------------------------- particles (player-specific / directional)
        Syntax.effect("show %number% of %particle% at %location% to %players%[ offset by %-number%, %-number%, %-number%][ with speed %-number%]", (c, a) -> {
            Loc l = Mc.needLoc(a[2], c);
            int count = (int) Types.toNum(a[0].one(c));
            if (!Limits.allowParticles(count)) throw new SkriptException("Too many particles this tick (limit " + Limits.maxParticlesPerTick + ")");
            net.minecraft.core.particles.ParticleOptions opt = McTypes.particle(a[1].one(c));
            for (ServerPlayer p : Mc.players(a[3], c))
                l.level().sendParticles(p, opt, false, false, l.x(), l.y(), l.z(), count, num(a, 4, c), num(a, 5, c), num(a, 6, c), num(a, 7, c));
        });
        // Directional particles: vanilla treats count 0 as "offset is the direction, speed scales it".
        Syntax.effect("show directional %particle% at %location% (toward|towards|in direction) %vector%[ with speed %-number%][ to %-players%]", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c);
            Types.Vector d = (Types.Vector) a[2].one(c);
            net.minecraft.core.particles.ParticleOptions opt = McTypes.particle(a[0].one(c));
            double speed = a.length > 3 && a[3] != null ? Types.toNum(a[3].one(c)) : 1d;
            if (a.length > 4 && a[4] != null) { for (ServerPlayer p : Mc.players(a[4], c)) l.level().sendParticles(p, opt, false, false, l.x(), l.y(), l.z(), 0, d.x(), d.y(), d.z(), speed); }
            else l.level().sendParticles(opt, l.x(), l.y(), l.z(), 0, d.x(), d.y(), d.z(), speed);
        });

        // ---------------------------------------------------------- recipes (inspect / award / revoke; recipe registration needs a datapack reload design)
        Syntax.expr("all recipe (ids|keys)", a -> Expr.fn(c -> {
            if (Mc.server == null) return List.of();
            List<Object> out = new ArrayList<>();
            for (var h : Mc.server.getRecipeManager().getRecipes()) out.add(h.id().identifier().toString());
            return out;
        }));
        Syntax.cond("recipe %string% exists", (c, a) -> recipe(Types.str(a[0].one(c))) != null);
        Syntax.expr("recipe type of %string%", a -> Expr.fn(c -> {
            var h = recipe(Types.str(a[0].one(c))); if (h == null) return null;
            return net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(h.value().getType()).toString();
        }));
        Syntax.effect("(grant|unlock) recipe %string% to %players%", (c, a) -> {
            var h = recipe(Types.str(a[0].one(c))); if (h == null) throw new SkriptException("Unknown recipe '" + Types.str(a[0].one(c)) + "'");
            for (ServerPlayer p : Mc.players(a[1], c)) p.awardRecipes(List.of(h));
        });
        Syntax.effect("(revoke|lock) recipe %string% from %players%", (c, a) -> {
            var h = recipe(Types.str(a[0].one(c))); if (h == null) throw new SkriptException("Unknown recipe '" + Types.str(a[0].one(c)) + "'");
            for (ServerPlayer p : Mc.players(a[1], c)) p.resetRecipes(List.of(h));
        });

        // ---------------------------------------------------------- structures
        Syntax.expr("nearest structure %string% (from|to|near) %location%[ within %-number% chunks]", a -> Expr.fn(c -> {
            Loc l = Mc.needLoc(a[1], c);
            Identifier key = Identifier.parse(Types.str(a[0].one(c)).contains(":") ? Types.str(a[0].one(c)) : "minecraft:" + Types.str(a[0].one(c)));
            var lookup = l.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE);
            var holder = lookup.get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE, key));
            if (holder.isEmpty()) throw new SkriptException("Unknown structure '" + key + "'");
            int radius = a.length > 2 && a[2] != null ? (int) Types.toNum(a[2].one(c)) : 100;
            var pos = l.level().findNearestMapStructure(net.minecraft.core.HolderSet.direct(holder.get()), l.pos(), Math.max(1, Math.min(radius, 500)), false);
            return pos == null ? null : new Loc(l.level(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0f, 0f);
        }));
        Syntax.expr("all structure (ids|keys)", a -> Expr.fn(c -> {
            if (Mc.server == null) return List.of();
            List<Object> out = new ArrayList<>();
            Mc.server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).keySet().forEach(k -> out.add(k.toString()));
            return out;
        }));

        // ---------------------------------------------------------- ray tracing
        Syntax.expr("ray[ ]traced block from %entity% [within %-number% blocks]", a -> Expr.fn(c -> {
            BlockHitResult r = traceBlock(first(a[0], c), a.length > 1 && a[1] != null ? Types.toNum(a[1].one(c)) : 5d);
            return r.getType() == HitResult.Type.MISS ? null : new Blk(Mc.lvl(first(a[0], c)), r.getBlockPos());
        }));
        Syntax.expr("ray[ ]trace hit location from %entity% [within %-number% blocks]", a -> Expr.fn(c -> {
            Entity e = first(a[0], c);
            BlockHitResult r = traceBlock(e, a.length > 1 && a[1] != null ? Types.toNum(a[1].one(c)) : 5d);
            if (r.getType() == HitResult.Type.MISS) return null;
            Vec3 v = r.getLocation();
            return new Loc(Mc.lvl(e), v.x, v.y, v.z, 0f, 0f);
        }));
        Syntax.expr("ray[ ]traced entity from %entity% [within %-number% blocks]", a -> Expr.fn(c -> {
            Entity e = first(a[0], c);
            double range = a.length > 1 && a[1] != null ? Types.toNum(a[1].one(c)) : 20d;
            Vec3 from = e.getEyePosition(), to = from.add(e.getViewVector(1.0f).scale(range));
            // stop at the first solid block so entities behind walls are not hit
            BlockHitResult wall = e.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
            AABB box = e.getBoundingBox().expandTowards(to.subtract(from)).inflate(1.0);
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(e, from, to, box, t -> !t.isSpectator() && t.isPickable() && t != e, range * range);
            return hit == null ? null : hit.getEntity();
        }));
    }


    private static double num(Expr[] a, int i, Ctx c) { return a.length > i && a[i] != null ? Types.toNum(a[i].one(c)) : 0d; }
    private static net.minecraft.world.item.crafting.RecipeHolder<?> recipe(String id) {
        if (Mc.server == null) throw new SkriptException("Server not running");
        Identifier key = Identifier.parse(id.contains(":") ? id : "minecraft:" + id);
        return Mc.server.getRecipeManager().byKey(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, key)).orElse(null);
    }
    private static Expr crit(Expr[] a, boolean remaining) {
        return new Expr() {
            @Override public boolean isList() { return true; }
            @Override public List<Object> all(Ctx c) {
                List<ServerPlayer> ps = Mc.players(a[1], c); if (ps.isEmpty()) return List.of();
                AdvancementProgress pr = ps.get(0).getAdvancements().getOrStartProgress(adv(Types.str(a[0].one(c))));
                return new ArrayList<Object>(toList(remaining ? pr.getRemainingCriteria() : pr.getCompletedCriteria()));
            }
        };
    }
    private static List<String> toList(Iterable<String> it) { List<String> l = new ArrayList<>(); for (String s : it) l.add(s); return l; }
    private static Entity first(Expr e, Ctx c) {
        List<Entity> l = Mc.of(e, c, Entity.class);
        if (l.isEmpty()) throw new SkriptException("No entity to ray trace from");
        return l.get(0);
    }
    private static BlockHitResult traceBlock(Entity e, double range) {
        Vec3 from = e.getEyePosition(), to = from.add(e.getViewVector(1.0f).scale(Math.max(0, Math.min(range, 256))));
        return e.level().clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, e));
    }
}
