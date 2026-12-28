package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.*;

/**
 * Pumpkin catalog batch 16, Minecraft-facing: glue for the region system (positions, players, blocks, enter/leave tracker,
 * persistence), click / inventory-click / world / weather event variants, entities-in-world / nearest / last-spawned,
 * spawnable conditions, RGB dyeing and goat horns.
 * NOT compiled against 26.3 jars and NOT run on a live server (the engine part, {@link PumpkinBatch16}, is tested).
 */
public final class PumpkinBatch16Minecraft {
    private PumpkinBatch16Minecraft() {}

    private static final Set<String> SEEN = new HashSet<>();
    private static final ExecutorService SAVER = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "skfabric-regions"); t.setDaemon(true); return t; });
    private static Path regionFile;

    // ------------------------------------------------------------------ lifecycle
    /** Loads regions and starts autosave; called once from SkMod with the script root. */
    public static void init(Path root) {
        regionFile = root.resolve("regions.tsv");
        try { Regions.load(regionFile); }
        catch (IOException e) { Bus.error("[regions] could not load " + regionFile + ": " + e, e); }
        Regions.onChange = () -> SAVER.execute(PumpkinBatch16Minecraft::saveNow);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> saveNow());
    }
    private static void saveNow() {
        if (regionFile == null) return;
        try { Regions.save(regionFile); } catch (IOException e) { Bus.error("[regions] could not save: " + e, e); }
    }

    private static Regions.Point point(Object o) {
        if (o instanceof Regions.Point p) return p;
        Loc l = Mc.locOf(o);
        return l == null ? null : new Regions.Point(Mc.worldName(l.level()), l.x(), l.y(), l.z());
    }
    private static String key(Object o) {
        if (o instanceof ServerPlayer p) return p.getUUID().toString();
        if (o instanceof UUID u) return u.toString();
        if (o == null) return null;
        String s = Types.str(o);
        try { return UUID.fromString(s).toString(); } catch (IllegalArgumentException ignored) { }
        Object online = Mc.player(s);
        return online instanceof ServerPlayer p ? p.getUUID().toString() : s.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ registration
    public static void register() {
        Regions.locator = PumpkinBatch16Minecraft::point;
        Regions.playerKey = PumpkinBatch16Minecraft::key;
        Regions.playerOf = k -> {
            try { Object p = Mc.server == null ? null : Mc.server.getPlayerList().getPlayer(UUID.fromString(k)); if (p != null) return p; } catch (IllegalArgumentException ignored) { }
            return k;
        };
        Regions.blockOf = (w, xyz) -> { ServerLevel l = Mc.world(w); return l == null ? w + ":" + xyz[0] + "," + xyz[1] + "," + xyz[2] : new Blk(l, new net.minecraft.core.BlockPos(xyz[0], xyz[1], xyz[2])); };
        // Record 318: `event-location` falls back to the event's block, entity or player.
        Exprs.locationFallback = c -> { for (String k : new String[]{"block", "entity", "player"}) { Loc l = Mc.locOf(c.get(k)); if (l != null) return l; } return null; };

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            if (!Bus.has("region enter") && !Bus.has("region leave")) { if (!SEEN.isEmpty()) { SEEN.clear(); for (ServerPlayer p : Mc.online()) Regions.forget(p.getUUID().toString()); } return; }
            for (ServerPlayer p : Mc.online()) {
                String k = p.getUUID().toString();
                Regions.Move m = Regions.update(k, point(p));
                if (!SEEN.add(k)) {           // first sighting only records a baseline, so loading a script does not fake "enter" events
                    for (Regions.Region r : m.left()) fire("region leave", p, r);
                    for (Regions.Region r : m.entered()) fire("region enter", p, r);
                }
            }
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> { String k = h.getPlayer().getUUID().toString(); SEEN.remove(k); Regions.forget(k); });

        registerEvents();
        registerConditions();
        registerExpressions();
        registerEffects();
    }

    private static void fire(String ev, ServerPlayer p, Regions.Region r) {
        Bus.fire(ev, c -> c.set("player", p).set("region", r).set("world", Mc.lvl(p)));
    }

    // ------------------------------------------------------------------ events
    private static Predicate<Ctx> both(Predicate<Ctx> a, Predicate<Ctx> b) { return a == null ? b : b == null ? a : a.and(b); }
    private static Predicate<Ctx> target(Expr spec) {
        if (spec == null) return null;
        return c -> {
            List<Object> sp = spec.all(c);
            if (c.get("entity") != null && Mc.entityMatches(c.get("entity"), sp)) return true;
            return c.get("block") != null && Mc.itemMatches(c.get("block"), sp) || c.get("item") != null && Mc.itemMatches(c.get("item"), sp);
        };
    }
    private static Predicate<Ctx> holding(Expr spec) { return spec == null ? null : c -> Mc.itemMatches(c.get("item"), spec.all(c)); }
    private static Predicate<Ctx> inWorld(Expr spec) { return spec == null ? null : c -> spec.all(c).contains(c.get("world")); }

    private static void registerEvents() {
        // Record 524: right / left / generic click, with a target and/or a held item in either order.
        String[][] kinds = {{"right click", "right(| |-)[mouse(| |-)]"}, {"left click", "left(| |-)[mouse(| |-)]"}, {"click", "[mouse(| |-)]"}};
        for (String[] k : kinds) {
            event(k[0], k[1] + "click[ing] [on %-itemtype/entitytype%] [(with|using|holding) %-itemtype%]", a -> both(target(a[0]), holding(a[1])));
            event(k[0], k[1] + "click[ing] (with|using|holding) %itemtype% on %itemtype/entitytype%", a -> both(holding(a[0]), target(a[1])));
        }
        // Record 409: block damage = the player starts breaking a block.
        event("block damage", "block damag(e|ing) [of %-itemtypes%]", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("block"), a[0].all(c)));
        // Record 514: inventory click filtered by the clicked item.
        event("inventory click", "[player] inventory[ |-]click[ing] [[at] %-itemtypes%]", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("item"), a[0].all(c)));
        // Records 528 / 529: world save (hook: GenWorldSaveMixin) and world init (same moment as world load), optionally for given worlds.
        event("world save", "world sav(e|ing) [of %-worlds%]", a -> inWorld(a[0]));
        event("world load", "world init[ialization|ialisation] [of %-worlds%]", a -> inWorld(a[0]));
        // Record 532: weather change to a specific weather.
        event("weather change", "weather change to (clear|sun|sunny)", a -> c -> "clear".equals(String.valueOf(c.get("weather"))));
        event("weather change", "weather change to rain[ing]", a -> c -> "rain".equals(String.valueOf(c.get("weather"))));
        event("thunder change", "weather change to (thunder|storm)", a -> null);
    }

    // ------------------------------------------------------------------ conditions (record 140)
    private static boolean spawnable(Ctx c, Expr[] a) {
        List<Object> types = a[0].all(c);
        if (types.isEmpty()) return false;
        Object flags = null;
        if (a[1] != null) { Object w = a[1].one(c); if (w instanceof ServerLevel l) flags = Mc.tryInvoke(l, "enabledFeatures"); }
        for (Object o : types) {
            if (!(o instanceof EntityType<?> t)) return false;
            Object summon = Mc.tryInvoke(t, "canSummon");
            if (summon instanceof Boolean b && !b) return false;
            if (flags != null && Mc.tryInvoke(t, "isEnabled", flags) instanceof Boolean en && !en) return false;
        }
        return true;
    }
    private static void registerConditions() {
        String w = "[ in [the] [world] %-world%]";
        cond("%entitydatas% (is|are) spawnable" + w, (c, a) -> spawnable(c, a));
        cond("%entitydatas% can be spawned" + w, (c, a) -> spawnable(c, a));
        cond("%entitydatas% (isn't|is not|aren't|are not) spawnable" + w, (c, a) -> !spawnable(c, a));
        cond("%entitydatas% (can't|can not|cannot) be spawned" + w, (c, a) -> !spawnable(c, a));
    }

    // ------------------------------------------------------------------ expressions (170, 313, 339)
    private static List<Entity> entitiesOf(Expr types, ServerLevel level, Predicate<Entity> extra, Ctx c) {
        List<Object> specs = types.all(c);
        List<Entity> out = new ArrayList<>();
        for (Entity e : level.getAllEntities()) if (Mc.entityMatches(e, specs) && (extra == null || extra.test(e))) out.add(e);
        return out;
    }
    private static Expr entities(java.util.function.Function<Ctx, List<Entity>> f) {
        return new Expr() { public boolean isList() { return true; } public List<Object> all(Ctx c) { return new ArrayList<>(f.apply(c)); } };
    }
    private static Object nearest(Expr types, Expr rel, Ctx c) {
        Object ref = rel != null ? rel.one(c) : c.get("player") != null ? c.get("player") : c.get("entity");
        Loc from = Mc.locOf(ref);
        if (from == null) throw new SkriptException("No location to measure the nearest entity from");
        Entity best = null; double bd = Double.MAX_VALUE;
        for (Entity e : entitiesOf(types, from.level(), x -> x != ref, c)) { double d = e.distanceToSqr(from.vec()); if (d < bd) { bd = d; best = e; } }
        return best;
    }
    private static void registerExpressions() {
        String lead = "(all [[of] the]|the|every) ";
        expr(lead + "%entitydatas% (in|of) [world[s]] %worlds%", a -> entities(c -> {
            List<Entity> out = new ArrayList<>();
            for (Object w : a[1].all(c)) if (w instanceof ServerLevel l) out.addAll(entitiesOf(a[0], l, null, c));
            return out; }));
        expr(lead + "%entitydatas% (within|[with]in radius) %number% [(block[s]|met(er|re)[s])] (of|around) %location%", a -> entities(c -> {
            Loc l = Mc.needLoc(a[2], c); double r = Math.max(0, Math.min(512, Mc.num(a[1], c, 0)));
            return entitiesOf(a[0], l.level(), e -> e.distanceToSqr(l.vec()) <= r * r, c); }));
        expr(lead + "%entitydatas% within %location% and %location%", a -> entities(c -> {
            Loc p = Mc.needLoc(a[1], c), q = Mc.needLoc(a[2], c);
            AABB box = new AABB(Math.min(p.x(), q.x()), Math.min(p.y(), q.y()), Math.min(p.z(), q.z()), Math.max(p.x(), q.x()) + 1, Math.max(p.y(), q.y()) + 1, Math.max(p.z(), q.z()) + 1);
            return entitiesOf(a[0], p.level(), e -> e.getBoundingBox().intersects(box), c); }));
        expr("[the] (nearest|closest) %entitydatas% [[relative] to %entity/location%]", a -> Expr.fn(c -> nearest(a[0], a[1], c)));
        expr("[the] %entitydatas% (nearest|closest) [to %entity/location%]", a -> Expr.fn(c -> nearest(a[0], a[1], c)));
        // Record 339 (spawned form; the `shot` form has no source of "last shot" yet).
        expr("[the] [last[ly]] spawned %entitydata%", a -> Expr.fn(c -> {
            Entity e = Mc.lastSpawned;
            if (e == null) return null;
            List<Object> types = a[0].all(c);
            if (types.isEmpty()) return e;
            for (Object t : types) {
                if (t instanceof Entity x && x == e) return e;
                if (!(t instanceof Entity) && Mc.entityMatches(e, List.of(t))) return e;
            }
            return null; }));
    }

    // ------------------------------------------------------------------ effects (095-01 RGB dye, 001 goat horns)
    private static int rgb(Ctx c, Expr[] a) {
        int r = clamp(Mc.num(a[1], c, 0)), g = clamp(Mc.num(a[2], c, 0)), b = clamp(Mc.num(a[3], c, 0));
        return (r << 16) | (g << 8) | b;
    }
    private static int clamp(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    private static void horns(Ctx c, Expr livingEntities, String source) {
        String s = source.toLowerCase(Locale.ROOT);
        boolean remove = s.startsWith("remove");
        boolean left = s.contains("left horn") || !s.contains("right horn"), right = s.contains("right horn") || !s.contains("left horn");
        for (Object o : livingEntities.all(c)) {
            if (!(o instanceof LivingEntity e) || !e.getClass().getSimpleName().equals("Goat")) throw new SkriptException("Horns can only be changed on goats");
            if (left) setHorn(e, "DATA_HAS_LEFT_HORN", !remove);
            if (right) setHorn(e, "DATA_HAS_RIGHT_HORN", !remove);
        }
    }
    /** Goat horns are synched entity data; the accessor fields are private, so they are read reflectively (a missing field is reported, not ignored). */
    private static void setHorn(LivingEntity goat, String field, boolean has) {
        Object accessor = Mc.getField(null, goat.getClass(), field);
        if (accessor == null) throw new SkriptException("This version has no goat horn data '" + field + "'");
        Object data = Mc.tryInvoke(goat, "getEntityData");
        if (data == null) throw new SkriptException("Could not change goat horns in this version");
        Mc.tryInvoke(data, "set", accessor, has);
    }

    private static void registerEffects() {
        effect("(dye|colo[u]r|paint) %itemtypes% \\(%number%, %number%, %number%\\)", (c, a) -> {
            int rgb = rgb(c, a);
            for (Object o : a[0].all(c)) {
                ItemStack st = Mc.liveStack(o, "Dyeing");
                st.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(rgb));
            }
        });
        effectDetailed("remove [the] (left horn[s]|right horn[s]|both horns) of %livingentities%", (c, a, s) -> horns(c, a[0], s));
        effectDetailed("remove %livingentities%'[s] (left horn[s]|right horn[s]|horns)", (c, a, s) -> horns(c, a[0], s));
        effectDetailed("(regrow|replace) [the] (left horn[s]|right horn[s]|both horns) of %livingentities%", (c, a, s) -> horns(c, a[0], s));
        effectDetailed("(regrow|replace) %livingentities%'[s] (left horn[s]|right horn[s]|horns)", (c, a, s) -> horns(c, a[0], s));
    }
}
