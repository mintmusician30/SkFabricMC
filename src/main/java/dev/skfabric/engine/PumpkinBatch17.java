package dev.skfabric.engine;

/**
 * Batch 17 (pure engine, tested): direction offsets for locations, the usable form of Pumpkin records 319/104
 * (`location %directions% %location%`, `at`). SkFabric has no standalone direction type, so each direction is written together
 * with its location: `3 blocks above %location%`, `2 blocks north of %location%`, plus the one-block forms.
 * Axes follow Minecraft: north = -Z, south = +Z, east = +X, west = -X, up = +Y.
 */
public final class PumpkinBatch17 {
    private PumpkinBatch17() {}

    /** Moves a location-like value; the Minecraft layer replaces this to handle its own location type. */
    public static volatile Shifter shift = (o, dx, dy, dz) -> o instanceof Regions.Point p ? new Regions.Point(p.world(), p.x() + dx, p.y() + dy, p.z() + dz) : null;
    @FunctionalInterface public interface Shifter { Object apply(Object location, double dx, double dy, double dz); }

    private static Object move(Ctx c, Expr n, Expr loc, double ux, double uy, double uz) {
        Object nv = n == null ? null : n.one(c);
        double k = nv == null ? 1 : Types.toNum(nv);
        Object base = loc.one(c);
        if (base == null) return null;
        Object r = shift.apply(base, ux * k, uy * k, uz * k);
        if (r == null) throw new SkriptException("Expected a location to move from");
        return r;
    }

    public static void register() {
        String[][] dirs = {{"above", "0,1,0"}, {"below", "0,-1,0"}, {"north of", "0,0,-1"}, {"south of", "0,0,1"}, {"east of", "1,0,0"}, {"west of", "-1,0,0"}};
        for (String[] d : dirs) {
            String[] v = d[1].split(",");
            double x = Double.parseDouble(v[0]), y = Double.parseDouble(v[1]), z = Double.parseDouble(v[2]);
            Syntax.expr("%number% block[s] " + d[0] + " %location%", a -> Expr.fn(c -> move(c, a[0], a[1], x, y, z)));
            if (x != 0 || z != 0) Syntax.expr("[the] (location|block) " + d[0] + " %location%", a -> Expr.fn(c -> move(c, null, a[0], x, y, z)));
        }
    }
}
