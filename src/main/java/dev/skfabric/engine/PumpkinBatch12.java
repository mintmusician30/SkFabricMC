package dev.skfabric.engine;

import java.util.*;

/**
 * Pumpkin catalog batch 12 (pure engine, tested under JDK 21): metadata values (273-01, 160),
 * recursive lists (225), parse logs (554), and the direction maths behind record 257.
 */
public final class PumpkinBatch12 {
    private PumpkinBatch12() {}

    /** Errors from the most recent Parser.load call. */
    public static volatile List<String> lastParseLogs = List.of();
    private static final Map<Object, Map<String, Object>> META = Collections.synchronizedMap(new WeakHashMap<>());

    public static Object getMeta(Object holder, String key) { Map<String, Object> m = META.get(holder); return m == null ? null : m.get(key.toLowerCase(Locale.ROOT)); }
    public static void setMeta(Object holder, String key, Object v) {
        if (holder == null) return;
        if (v == null) { Map<String, Object> m = META.get(holder); if (m != null) m.remove(key.toLowerCase(Locale.ROOT)); return; }
        META.computeIfAbsent(holder, k -> new HashMap<>()).put(key.toLowerCase(Locale.ROOT), v);
    }
    public static boolean hasMeta(Object holder, String key) { return getMeta(holder, key) != null; }

    /** Unit offset for a compass/vertical word, or null. North is -Z, east is +X (Minecraft convention). */
    public static int[] offset(String word) {
        return switch (word.toLowerCase(Locale.ROOT)) {
            case "north" -> new int[]{0, 0, -1}; case "south" -> new int[]{0, 0, 1};
            case "east" -> new int[]{1, 0, 0};   case "west" -> new int[]{-1, 0, 0};
            case "up", "above", "over" -> new int[]{0, 1, 0}; case "down", "below", "under", "beneath" -> new int[]{0, -1, 0};
            default -> null;
        };
    }
    /** Horizontal unit vector in front of an entity with this yaw (degrees); yaw 0 faces +Z. */
    public static double[] forward(double yaw) { double r = Math.toRadians(yaw); return new double[]{-Math.sin(r), 0, Math.cos(r)}; }
    /** Horizontal unit vector to the right of an entity with this yaw. */
    public static double[] right(double yaw) { double r = Math.toRadians(yaw); return new double[]{-Math.cos(r), 0, -Math.sin(r)}; }

    private static String s(Expr e, Ctx c) { Object o = e.one(c); return o == null ? null : Types.str(o); }

    public static void register() {
        Syntax.expr("%objects%'[s] metadata [(value|tag)[s]] %string%", a -> new Expr() {
            public List<Object> all(Ctx c) { Object h = a[0].one(c); String k = s(a[1], c); Object v = h == null || k == null ? null : getMeta(h, k); return Types.list(v); }
            public boolean changeable() { return true; }
            public void change(Ctx c, Mode m, List<Object> v) {
                Object h = a[0].one(c); String k = s(a[1], c); if (h == null || k == null) return;
                if (m == Mode.DELETE) setMeta(h, k, null);
                else if (m == Mode.SET) setMeta(h, k, v.isEmpty() ? null : v.get(0));
                else if (m == Mode.ADD) { Object cur = getMeta(h, k); setMeta(h, k, Types.add(cur, v.isEmpty() ? null : v.get(0))); }
                else throw new SkriptException("Metadata can be set, added to or deleted");
            }
        });
        Syntax.expr("metadata [(value|tag)[s]] %strings% of %metadataholders%", a -> new Expr() {
            public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>();
                for (Object h : a[1].all(c)) for (Object k : a[0].all(c)) { Object v = getMeta(h, Types.str(k)); if (v != null) out.add(v); }
                return out;
            }
            public boolean changeable() { return true; }
            public void change(Ctx c, Mode m, List<Object> v) {
                Object value = v.isEmpty() ? null : v.get(0);
                for (Object h : a[1].all(c)) for (Object k : a[0].all(c)) {
                    String key = Types.str(k); if (key == null) continue;
                    if (m == Mode.DELETE || value == null) setMeta(h, key, null);
                    else if (m == Mode.SET) setMeta(h, key, value);
                    else if (m == Mode.ADD) setMeta(h, key, Types.add(getMeta(h, key), value));
                    else if (m == Mode.REMOVE) setMeta(h, key, Types.sub(getMeta(h, key), value));
                    else throw new SkriptException("Metadata can be set, added to or deleted");
                }
            }
        });
        Syntax.cond("%objects% (has|have) metadata [(value|tag)[s]] %strings%", (c, a) -> hasAll(a[0], a[1], c, true));
        Syntax.cond("%objects% (doesn't|does not|do not|don't) have metadata [(value|tag)[s]] %strings%", (c, a) -> hasAll(a[0], a[1], c, false));

        // record 225: every value under a list variable, including nested sub-lists.
        Syntax.expr("recursive %objects%", a -> c -> a[0].all(c));
        // record 554
        Syntax.expr("[the] [last] parse logs", a -> c -> new ArrayList<Object>(lastParseLogs));
    }

    private static boolean hasAll(Expr holders, Expr keys, Ctx c, boolean want) {
        List<Object> hs = holders.all(c), ks = keys.all(c); if (hs.isEmpty() || ks.isEmpty()) return false;
        for (Object h : hs) for (Object k : ks) if (hasMeta(h, Types.str(k)) != want) return false;
        return true;
    }
}
