package dev.skfabric.engine;

import java.util.*;

/**
 * SkBee "bound" syntax mapped onto the built-in {@link Regions} store (a bound is a cuboid region): coordinate accessors, lookup at a location,
 * `create bound`, direction-aware contains, and the bound enter/exit events (aliases of region enter/leave). Temporary bounds are not supported,
 * so "temporary bounds" is always empty.
 */
public final class BoundSyntax {
    private BoundSyntax() {}

    private static Regions.Region region(Object o) {
        if (o instanceof Regions.Region r) return r;
        return o instanceof CharSequence cs ? Regions.get(cs.toString()) : null;
    }
    private static double[] offset(Object dir) {
        String s = Types.str(dir).toLowerCase(Locale.ROOT).trim();
        return switch (s) {
            case "above", "up", "upward", "upwards" -> new double[]{0, 1, 0};
            case "below", "down", "downward", "downwards" -> new double[]{0, -1, 0};
            case "north" -> new double[]{0, 0, -1};
            case "south" -> new double[]{0, 0, 1};
            case "east" -> new double[]{1, 0, 0};
            case "west" -> new double[]{-1, 0, 0};
            default -> new double[]{0, 0, 0};
        };
    }
    private static boolean containsAt(Expr regions, Expr dirs, Expr locs, Ctx c) {
        List<Object> rs = regions.all(c), ds = dirs.all(c), ls = locs.all(c);
        if (rs.isEmpty() || ls.isEmpty()) return false;
        double[] d = new double[3];
        for (Object o : ds) { double[] x = offset(o); d[0] += x[0]; d[1] += x[1]; d[2] += x[2]; }
        for (Object ro : rs) {
            Regions.Region r = region(ro); if (r == null) return false;
            for (Object lo : ls) { Regions.Point p = Regions.locator.apply(lo); if (p == null || !r.contains(new Regions.Point(p.world(), p.x() + d[0], p.y() + d[1], p.z() + d[2]))) return false; }
        }
        return true;
    }

    public static void register() {
        String[] axes = {"x", "y", "z"};
        for (int i = 0; i < 3; i++) {
            final int ax = i;
            for (boolean greater : new boolean[]{true, false})
                Syntax.expr((greater ? "greater " : "lesser ") + axes[i] + " coord[inate] of %bounds%", a -> c -> {
                    List<Object> out = new ArrayList<>();
                    for (Object o : a[0].all(c)) { Regions.Region r = region(o); if (r == null) continue; int v = ax == 0 ? (greater ? r.maxX : r.minX) : ax == 1 ? (greater ? r.maxY : r.minY) : (greater ? r.maxZ : r.minZ); out.add((double) v); }
                    return out; });
        }
        Syntax.cond("[[the] region] %regions% contain[s] %directions% %locations%", (c, a) -> containsAt(a[0], a[1], a[2], c));
        Syntax.cond("[[the] region] %regions% (do|does)(n't| not) contain %directions% %locations%", (c, a) -> {
            List<Object> rs = a[0].all(c); if (rs.isEmpty() || a[2].all(c).isEmpty()) return false;
            return !containsAt(a[0], a[1], a[2], c); });
        for (String[] v : new String[][]{{"", "bound[s]", "n"}, {"non[-| ]temporary ", "bound[s]", "n"}, {"temporary ", "bound[s]", "t"}, {"", "bound id[s]", "i"}, {"non[-| ]temporary ", "bound id[s]", "i"}, {"temporary ", "bound id[s]", "t"}}) {
            final boolean ids = v[2].equals("i"), temp = v[2].equals("t");
            Syntax.expr("[all [[of] the]|the] " + v[0] + v[1] + " at %locations%", a -> c -> {
                List<Object> out = new ArrayList<>(); if (temp) return out;
                for (Object o : a[0].all(c)) { Regions.Point p = Regions.locator.apply(o); if (p != null) for (Regions.Region r : Regions.at(p)) out.add(ids ? r.name : r); }
                return out; });
            Syntax.expr("[all] " + v[0] + v[1] + " [in %-worlds%]", a -> c -> {
                List<Object> out = new ArrayList<>(); if (temp) return out;
                Set<String> worlds = new HashSet<>(); if (a[0] != null) for (Object w : a[0].all(c)) worlds.add(Types.str(w));
                for (Regions.Region r : Regions.all()) if (worlds.isEmpty() || worlds.contains(r.world)) out.add(ids ? r.name : r);
                return out; });
        }
        Syntax.effect("create [a[n]] [new] [:temporary] [:full] bound with id %string% (within|between) %block/location% and %block/location%", (c, a) -> {
            String id = Types.str(a[0].one(c));
            if (!Regions.validName(id)) throw new SkriptException("'" + id + "' is not a valid bound id (letters, digits, '_', '.', '-')");
            Regions.Point p1 = Regions.locator.apply(a[1].one(c)), p2 = Regions.locator.apply(a[2].one(c));
            if (p1 == null || p2 == null) throw new SkriptException("A bound needs two locations or blocks");
            if (Regions.get(id) != null) throw new SkriptException("A bound with id '" + id + "' already exists");
            Regions.create(id, p1, p2);
        });
        Syntax.event("region enter", "(bound enter|enter bound) [with id %-string%]", a -> a[0] == null ? null : c -> region(c.get("region")) != null && region(c.get("region")).name.equalsIgnoreCase(Types.str(a[0].one(c))));
        Syntax.event("region leave", "(bound exit|exit bound) [with id %-string%]", a -> a[0] == null ? null : c -> region(c.get("region")) != null && region(c.get("region")).name.equalsIgnoreCase(Types.str(a[0].one(c))));
    }
}
