package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.AABB;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.Syntax.exprDetailed;

/**
 * Gap-list syntax, part 5: SkBee bounds. A bound is a named box (block-aligned, upper corner exclusive) in a world with optional
 * temporary/full-height flags, owners, members and string values. Non-temporary bounds are saved to config/skfabric-bounds.tsv.
 */
public final class GapListSyntaxPart5 {
    private GapListSyntaxPart5() {}

    public static final class Bound {
        String id; ServerLevel level; int x1, y1, z1, x2, y2, z2; boolean temp, full;
        final Set<UUID> owners = new LinkedHashSet<>(), members = new LinkedHashSet<>(); final Map<String, String> values = new LinkedHashMap<>();
        AABB box() { return new AABB(x1, y1, z1, x2, y2, z2); }
        @Override public String toString() { return "bound " + id; }
    }

    private static final Map<String, Bound> ALL = new LinkedHashMap<>();
    private static Bound last;
    private static boolean loaded;

    private static Path file() { return Mc.server.getServerDirectory().resolve("config").resolve("skfabric-bounds.tsv"); }
    private static void ensure() {
        if (loaded || Mc.server == null) return;
        loaded = true;
        try {
            Path f = file(); if (!Files.exists(f)) return;
            for (String line : Files.readAllLines(f)) {
                String[] p = line.split("\t", -1); if (p.length < 12) continue;
                ServerLevel l = Mc.world(p[2]); if (l == null) continue;
                Bound b = new Bound(); b.id = p[0]; b.level = l; b.full = p[1].equals("1");
                b.x1 = Integer.parseInt(p[3]); b.y1 = Integer.parseInt(p[4]); b.z1 = Integer.parseInt(p[5]); b.x2 = Integer.parseInt(p[6]); b.y2 = Integer.parseInt(p[7]); b.z2 = Integer.parseInt(p[8]);
                for (String u : p[9].split(",")) if (!u.isBlank()) b.owners.add(UUID.fromString(u));
                for (String u : p[10].split(",")) if (!u.isBlank()) b.members.add(UUID.fromString(u));
                for (String kv : p[11].split(";")) { int i = kv.indexOf('='); if (i > 0) b.values.put(dec(kv.substring(0, i)), dec(kv.substring(i + 1))); }
                ALL.put(b.id, b);
            }
        } catch (Exception e) { dev.skfabric.mc.SkMod.LOG.warn("Could not load bounds: {}", e.toString()); }
    }
    private static String enc(String s) { return s.replace("%", "%25").replace(";", "%3B").replace("=", "%3D").replace("\t", "%09").replace("\n", "%0A"); }
    private static String dec(String s) { return s.replace("%0A", "\n").replace("%09", "\t").replace("%3D", "=").replace("%3B", ";").replace("%25", "%"); }
    private static void save() {
        if (Mc.server == null) return;
        try {
            StringBuilder sb = new StringBuilder();
            for (Bound b : ALL.values()) {
                if (b.temp) continue;
                StringJoiner v = new StringJoiner(";"); b.values.forEach((k, x) -> v.add(enc(k) + "=" + enc(x)));
                sb.append(b.id.replace("\t", " ")).append('\t').append(b.full ? 1 : 0).append('\t').append(Mc.worldName(b.level)).append('\t')
                  .append(b.x1).append('\t').append(b.y1).append('\t').append(b.z1).append('\t').append(b.x2).append('\t').append(b.y2).append('\t').append(b.z2).append('\t')
                  .append(String.join(",", b.owners.stream().map(UUID::toString).toList())).append('\t').append(String.join(",", b.members.stream().map(UUID::toString).toList())).append('\t').append(v).append('\n');
            }
            Files.createDirectories(file().getParent()); Files.writeString(file(), sb.toString());
        } catch (Exception e) { dev.skfabric.mc.SkMod.LOG.warn("Could not save bounds: {}", e.toString()); }
    }

    private static int[] corner(Object o) {
        if (o instanceof Blk b) return new int[]{b.pos().getX(), b.pos().getY(), b.pos().getZ()};
        Loc l = Mc.locOf(o); if (l == null) throw new SkriptException("Expected a block or location, got " + Types.str(o));
        return new int[]{(int) Math.floor(l.x()), (int) Math.floor(l.y()), (int) Math.floor(l.z())};
    }
    private static ServerLevel levelOf(Object o) { return o instanceof Blk b ? b.level() : Mc.locOf(o).level(); }
    private static void shape(Bound b, Object p1, Object p2, boolean full) {
        int[] a = corner(p1), c = corner(p2);
        b.level = levelOf(p1); b.full = full;
        b.x1 = Math.min(a[0], c[0]); b.x2 = Math.max(a[0], c[0]) + 1; b.z1 = Math.min(a[2], c[2]); b.z2 = Math.max(a[2], c[2]) + 1;
        b.y1 = full ? b.level.getMinY() : Math.min(a[1], c[1]); b.y2 = full ? b.level.getMaxY() + 1 : Math.max(a[1], c[1]) + 1;
    }
    private static Bound create(String id, Object p1, Object p2, boolean temp, boolean full) {
        ensure();
        Bound b = new Bound(); b.id = id; b.temp = temp; shape(b, p1, p2, full);
        ALL.put(id, b); last = b; save(); return b;
    }
    public static Bound byId(String id) { ensure(); return ALL.get(id.trim()); }
    private static List<Bound> bounds(Expr e, Ctx c) { List<Bound> o = new ArrayList<>(); for (Object x : e.all(c)) if (x instanceof Bound b) o.add(b); return o; }
    private static UUID uuid(Object o) {
        if (o instanceof ServerPlayer p) return p.getUUID();
        Object id = o instanceof McTypes.Off f ? f.id() : o;
        try { return id instanceof UUID u ? u : UUID.fromString(Types.str(id)); } catch (IllegalArgumentException e) { throw new SkriptException("Expected a player, got " + Types.str(o)); }
    }
    private static Object person(UUID u) { ServerPlayer p = Mc.server.getPlayerList().getPlayer(u); return p != null ? p : u.toString(); }

    private static void prop(String name, Function<Bound, Object> f) {
        for (String p : new String[]{"[the] " + name + " of %bounds%", "%bounds%'[s] " + name})
            expr(p, a -> c -> { List<Object> o = new ArrayList<>(); for (Bound b : bounds(a[0], c)) { Object v = f.apply(b); if (v != null) o.add(v); } return o; });
    }
    private static Expr people(Expr bound, boolean owners) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) { List<Object> o = new ArrayList<>(); for (Bound b : bounds(bound, c)) for (UUID u : owners ? b.owners : b.members) o.add(person(u)); return o; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                for (Bound b : bounds(bound, c)) {
                    Set<UUID> s = owners ? b.owners : b.members;
                    if (m == Mode.SET || m == Mode.DELETE) s.clear();
                    for (Object o : v) { if (m == Mode.REMOVE) s.remove(uuid(o)); else if (m != Mode.DELETE) s.add(uuid(o)); }
                }
                save();
            }
        };
    }
    private static Loc cornerLoc(Bound b, int which) {
        double x = which == 1 ? b.x2 : which == 2 ? b.x1 : (b.x1 + b.x2) / 2.0, y = which == 1 ? b.y2 : which == 2 ? b.y1 : (b.y1 + b.y2) / 2.0, z = which == 1 ? b.z2 : which == 2 ? b.z1 : (b.z1 + b.z2) / 2.0;
        return new Loc(b.level, x, y, z, 0f, 0f);
    }
    private static boolean overlaps(Bound a, AABB o) { return a.box().intersects(o); }
    private static boolean overlaps(Bound a, Bound b) { return a.level == b.level && a.box().intersects(b.box()); }
    private static AABB between(Object p1, Object p2) {
        int[] a = corner(p1), c = corner(p2);
        return new AABB(Math.min(a[0], c[0]), Math.min(a[1], c[1]), Math.min(a[2], c[2]), Math.max(a[0], c[0]) + 1, Math.max(a[1], c[1]) + 1, Math.max(a[2], c[2]) + 1);
    }

    public static void register() {
        // ---- create / copy / resize
        for (boolean temp : new boolean[]{false, true}) for (boolean full : new boolean[]{false, true}) {
            String pat = "create [a[n]] [new] " + (temp ? "temporary " : "") + (full ? "full " : "") + "bound with id %string% (within|between) %block/location% and %block/location%";
            effect(pat, (c, a) -> create(Types.str(a[0].one(c)), a[1].one(c), a[2].one(c), temp, full));
        }
        effect("create [a[n]] copy of [bound] %bound% (with|using) [the] id %string%", (c, a) -> {
            ensure(); String id = Types.str(a[1].one(c));
            for (Bound s : bounds(a[0], c)) {
                Bound b = new Bound(); b.id = id; b.level = s.level; b.x1 = s.x1; b.y1 = s.y1; b.z1 = s.z1; b.x2 = s.x2; b.y2 = s.y2; b.z2 = s.z2; b.temp = s.temp; b.full = s.full;
                b.owners.addAll(s.owners); b.members.addAll(s.members); b.values.putAll(s.values); ALL.put(id, b); last = b;
            }
            save();
        });
        effect("resize bound %bound% (within|between) %block/location% and %block/location%", (c, a) -> { for (Bound b : bounds(a[0], c)) shape(b, a[1].one(c), a[2].one(c), false); save(); });
        effect("resize full bound %bound% (within|between) %block/location% and %block/location%", (c, a) -> { for (Bound b : bounds(a[0], c)) shape(b, a[1].one(c), a[2].one(c), true); save(); });
        effect("resize full bound %bound%", (c, a) -> { for (Bound b : bounds(a[0], c)) { b.full = true; b.y1 = b.level.getMinY(); b.y2 = b.level.getMaxY() + 1; } save(); });

        // ---- lookup
        expr("bound[s] (of|from|with) id[s] %strings%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { ensure(); List<Object> o = new ArrayList<>(); for (Object id : a[0].all(c)) { Bound b = ALL.get(Types.str(id)); if (b != null) o.add(b); } return o; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) { if (m != Mode.DELETE) throw new SkriptException("Bounds can only be deleted"); ensure(); for (Object id : a[0].all(c)) ALL.remove(Types.str(id)); save(); }
        });
        expr("[the] last[ly] created bound", a -> Expr.fn(c -> last));
        for (String kind : new String[]{"", "temporary ", "non-temporary "}) for (boolean ids : new boolean[]{false, true}) {
            final int k = kind.isEmpty() ? 0 : kind.startsWith("temp") ? 1 : 2;
            String what = "bound[s]" + (ids ? " id[s]" : "");
            java.util.function.BiFunction<Ctx, Bound, Object> out = (c, b) -> ids ? b.id : b;
            expr("[all] [the] " + kind + what + " [in %-worlds%]", a -> c -> {
                ensure(); List<Object> o = new ArrayList<>(); List<Object> ws = a[0] == null ? null : a[0].all(c);
                for (Bound b : ALL.values()) if ((k == 0 || (k == 1) == b.temp) && (ws == null || ws.contains(b.level))) o.add(out.apply(c, b));
                return o;
            });
            expr("[all] [the] " + kind + what + " at %locations%", a -> c -> {
                ensure(); List<Object> o = new ArrayList<>();
                for (Object lo : a[0].all(c)) { Loc l = Mc.locOf(lo); if (l == null) continue;
                    for (Bound b : ALL.values()) if (b.level == l.level() && (k == 0 || (k == 1) == b.temp) && b.box().contains(l.x(), l.y(), l.z())) o.add(out.apply(c, b)); }
                return o;
            });
        }

        // ---- properties
        prop("[bound] id", b -> b.id);
        prop("bound world", b -> b.level);
        expr("world of bound %bounds%", a -> c -> { List<Object> o = new ArrayList<>(); for (Bound b : bounds(a[0], c)) o.add(b.level); return o; });
        prop("bound center", b -> cornerLoc(b, 0));
        prop("bound greater corner", b -> cornerLoc(b, 1));
        prop("bound lesser corner", b -> cornerLoc(b, 2));
        prop("bound full state", b -> b.full);
        for (String side : new String[]{"greater", "lesser"}) for (int ax = 0; ax < 3; ax++) {
            final boolean g = side.equals("greater"); final int axis = ax;
            expr(side + " " + "xyz".charAt(ax) + " coord[inate] of %bounds%", a -> c -> {
                List<Object> o = new ArrayList<>(); for (Bound b : bounds(a[0], c)) o.add((double) (axis == 0 ? (g ? b.x2 : b.x1) : axis == 1 ? (g ? b.y2 : b.y1) : (g ? b.z2 : b.z1))); return o;
            });
        }
        expr("[the] bound owner[s] of %bound%", a -> people(a[0], true));
        expr("%bound%'[s] bound owner[s]", a -> people(a[0], true));
        expr("[the] bound member[s] of %bound%", a -> people(a[0], false));
        expr("%bound%'[s] bound member[s]", a -> people(a[0], false));
        for (String p : new String[]{"[the] bound (owner[s]|1:member[s]) of %bound%", "%bound%'[s] bound (owner[s]|1:member[s])"}) {
            exprDetailed(p, (a, src) -> people(a[0], !src.toLowerCase(Locale.ROOT).contains("member")));
        }
        exprDetailed("all [[of] the] bound (values|1:keys) (of|from) %bound%", (a, src) -> {
            boolean keys = src.toLowerCase(Locale.ROOT).contains("key");
            return Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Bound b : bounds(a[0], c)) o.addAll(keys ? b.values.keySet() : b.values.values()); return o; });
        });
        expr("bound value %string% (of|from) %bound%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { List<Object> o = new ArrayList<>(); for (Bound b : bounds(a[1], c)) { String v = b.values.get(Types.str(a[0].one(c))); if (v != null) o.add(v); } return o; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                for (Bound b : bounds(a[1], c)) { String k = Types.str(a[0].one(c)); if (m == Mode.DELETE || v.isEmpty()) b.values.remove(k); else b.values.put(k, Types.str(v.get(0))); }
                save();
            }
        });

        // ---- contents
        for (String p : new String[]{"[(all [[of] the]|the)] blocks within bound %bound%", "[(all [[of] the]|the)] bound blocks within %bound%"})
            expr(p, a -> c -> {
                List<Object> o = new ArrayList<>();
                for (Bound b : bounds(a[0], c)) {
                    long n = (long) (b.x2 - b.x1) * (b.y2 - b.y1) * (b.z2 - b.z1);
                    if (n > 2_000_000) throw new SkriptException("Bound " + b.id + " has " + n + " blocks; refusing to list more than 2,000,000");
                    for (int x = b.x1; x < b.x2; x++) for (int y = b.y1; y < b.y2; y++) for (int z = b.z1; z < b.z2; z++) o.add(new Blk(b.level, new BlockPos(x, y, z)));
                }
                return o;
            });
        for (String p : new String[]{"[(all [[of] the]|the)] %entitydatas% (of|in|within) bound[s] %bounds%", "[(all [[of] the]|the)] bound %entitydatas% (of|in|within) %bounds%"})
            expr(p, a -> c -> {
                List<Object> o = new ArrayList<>(); List<Object> types = a[0].all(c);
                for (Bound b : bounds(a[1], c))
                    for (Entity e : b.level.getEntities((Entity) null, b.box(), x -> types.isEmpty() || types.stream().anyMatch(t -> t instanceof EntityType<?> et && et == x.getType()))) o.add(e);
                return o;
            });

        // ---- conditions
        cond("%bound% (intersects with|overlaps) %bound%", (c, a) -> { for (Bound x : bounds(a[0], c)) for (Bound y : bounds(a[1], c)) if (overlaps(x, y)) return true; return false; });
        cond("%bound% doesn't (intersect with|overlap) %bound%", (c, a) -> { for (Bound x : bounds(a[0], c)) for (Bound y : bounds(a[1], c)) if (overlaps(x, y)) return false; return true; });
        cond("%bound% (intersects with|overlaps) %block/location% and %block/location%", (c, a) -> { AABB q = between(a[1].one(c), a[2].one(c)); for (Bound x : bounds(a[0], c)) if (overlaps(x, q)) return true; return false; });
        cond("%bound% (intersects with|overlaps) %location% and %location%", (c, a) -> { AABB q = between(a[1].one(c), a[2].one(c)); for (Bound x : bounds(a[0], c)) if (overlaps(x, q)) return true; return false; });
        cond("%bound% doesn't (intersect with|overlap) %location% and %location%", (c, a) -> { AABB q = between(a[1].one(c), a[2].one(c)); for (Bound x : bounds(a[0], c)) if (overlaps(x, q)) return false; return true; });
        cond("%bound% doesn't (intersect with|overlap) %block/location% and %block/location%", (c, a) -> { AABB q = between(a[1].one(c), a[2].one(c)); for (Bound x : bounds(a[0], c)) if (overlaps(x, q)) return false; return true; });
        cond("%bounds% (is|are) [a[n]] temporary bound[s]", (c, a) -> { var l = bounds(a[0], c); return !l.isEmpty() && l.stream().allMatch(b -> b.temp); });
        cond("%bounds% (isn't|is not|aren't|are not) [a[n]] temporary bound[s]", (c, a) -> { var l = bounds(a[0], c); return !l.isEmpty() && l.stream().noneMatch(b -> b.temp); });
    }
}
