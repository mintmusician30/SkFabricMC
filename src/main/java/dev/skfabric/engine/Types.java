package dev.skfabric.engine;

import java.util.*;
import java.util.function.Function;
import java.util.regex.*;

public final class Types {
    /** A point in time (epoch millis). Date +/- timespan gives a Date; Date - Date gives a timespan. */
    public record Date(long millis) {
        @Override public String toString() {
            return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.ofEpochMilli(millis)) + " UTC";
        }
    }

    /** Immutable three-dimensional vector used by vector expressions in the Pumpkin port. */
    public record Vector(double x, double y, double z) {
        public Vector add(Vector v) { return new Vector(x + v.x, y + v.y, z + v.z); }
        public Vector subtract(Vector v) { return new Vector(x - v.x, y - v.y, z - v.z); }
        public Vector scale(double n) { return new Vector(x * n, y * n, z * n); }
        public double dot(Vector v) { return x * v.x + y * v.y + z * v.z; }
        public Vector cross(Vector v) { return new Vector(y * v.z - z * v.y, z * v.x - x * v.z, x * v.y - y * v.x); }
        public double length() { return Math.sqrt(dot(this)); }
        public Vector normalize() { double n = length(); return n == 0 ? new Vector(0, 0, 0) : scale(1.0 / n); }
        @Override public String toString() { return "(" + Types.num(x) + ", " + Types.num(y) + ", " + Types.num(z) + ")"; }
    }

    public record Timespan(long ticks) {
        @Override public String toString() {
            long s = ticks / 20;
            if (ticks % 20 != 0 && ticks < 20) return ticks + " ticks";
            List<String> parts = new ArrayList<>();
            long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60, sec = s % 60;
            if (d > 0) parts.add(d + (d == 1 ? " day" : " days"));
            if (h > 0) parts.add(h + (h == 1 ? " hour" : " hours"));
            if (m > 0) parts.add(m + (m == 1 ? " minute" : " minutes"));
            if (sec > 0 || parts.isEmpty()) parts.add(sec + (sec == 1 ? " second" : " seconds"));
            if (parts.size() == 1) return parts.get(0);
            return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
        }
    }

    // ---- registries (Minecraft layer plugs in here) ----
    private static final Map<String, List<Function<String, Object>>> RESOLVERS = new LinkedHashMap<>();
    private static final List<Function<Object, String>> STRINGIFIERS = new ArrayList<>();
    private static final List<Function<Object, String>> KEYERS = new ArrayList<>();

    /** Registers a text-to-value resolver for one or more `a|b` type names. Closing the returned handle removes it again. */
    public static AutoCloseable resolver(String types, Function<String, Object> f) {
        List<String> keys = new ArrayList<>();
        for (String t : types.split("\\|")) { String k = norm(t); keys.add(k); RESOLVERS.computeIfAbsent(k, x -> new ArrayList<>()).add(f); }
        return () -> { for (String k : keys) { List<Function<String, Object>> l = RESOLVERS.get(k); if (l != null) l.remove(f); } };
    }
    private static final List<Function<Object, Integer>> SIZERS = new ArrayList<>();
    public static void sizer(Function<Object, Integer> f) { SIZERS.add(f); }
    public static Integer sizeOf(Object o) { for (var f : SIZERS) { Integer n = f.apply(o); if (n != null) return n; } return null; }
    public static AutoCloseable stringifier(Function<Object, String> f) { STRINGIFIERS.add(f); return () -> STRINGIFIERS.remove(f); }
    public static void keyer(Function<Object, String> f) { KEYERS.add(f); }
    public static void clearPlugins() { RESOLVERS.clear(); STRINGIFIERS.clear(); KEYERS.clear(); SIZERS.clear(); }

    /** True when a type name (singular or plural) has a registered resolver or is a built-in engine type. */
    public static boolean knownType(String name) {
        String n = norm(name).toLowerCase(Locale.ROOT);
        if (n.endsWith("s") && n.length() > 3) { String sing = n.substring(0, n.length() - 1); if (knownType0(sing)) return true; }
        return knownType0(n);
    }
    private static boolean knownType0(String n) {
        if (Set.of("string","number","integer","boolean","object","timespan","date","vector","location","text","time").contains(n)) return true;
        for (String key : RESOLVERS.keySet()) for (String k : key.split("\\|")) if (norm(k).equalsIgnoreCase(n)) return true;
        return false;
    }
    static String norm(String t) {
        t = t.trim().toLowerCase(Locale.ROOT);
        // Skript pattern markers: %-type% optional single, %~type% variable, %*type% raw string.
        int from = 0; while (from < t.length() && "-!~*".indexOf(t.charAt(from)) >= 0) from++;
        if (from > 0) t = t.substring(from);
        while (t.endsWith("*")) t = t.substring(0, t.length() - 1);
        if (t.endsWith("ies")) return t.substring(0, t.length() - 3) + "y";
        if (t.endsWith("s") && !t.endsWith("ss")) return t.substring(0, t.length() - 1);
        return t;
    }

    /** Resolve a bare word/phrase to a typed literal. types may be "a/b/c" or "object" (try everything). */
    public static Object resolve(String types, String text) {
        for (String t : types.split("/")) {
            t = norm(t);
            // Skript type names ignore spaces: `offline player` is the same type as `offlineplayer`.
            if (!RESOLVERS.containsKey(t)) { String squeezed = t.replace(" ", ""); if (RESOLVERS.containsKey(squeezed)) t = squeezed; }
            if (t.equals("object")) {
                // Prefer concrete Minecraft value types over type-specific or catch-all string resolvers.
                // Without this a broad resolver such as treetype turns every bare word into an underscore string
                // before itemtype/block/entity/world resolvers can parse it.
                LinkedHashMap<String, List<Function<String, Object>>> ordered = new LinkedHashMap<>();
                for (String k : OBJECT_PRIORITY) { List<Function<String, Object>> l = RESOLVERS.get(norm(k)); if (l != null) ordered.put(k, l); }
                for (var e : RESOLVERS.entrySet()) {
                    if (ordered.containsKey(e.getKey()) || OBJECT_NON_GENERIC.contains(e.getKey())) continue;
                    ordered.put(e.getKey(), e.getValue());
                }
                for (var l : ordered.values()) for (var f : l) { Object o = safe(f, text); if (o != null) return o; }
                continue;
            }
            for (var f : RESOLVERS.getOrDefault(t, List.of())) { Object o = safe(f, text); if (o != null) return o; }
        }
        return null;
    }
    private static final List<String> OBJECT_PRIORITY = List.of(
            "itemstack", "itemtype", "item", "inventory", "blockdata", "block",
            "entitytype", "livingentity", "entity", "entitydata", "player", "offlineplayer",
            "console", "commandsender", "world", "gamemode", "time", "color", "colour",
            "fireworktype", "statuseffect", "potioneffect", "effect", "enchantment", "particle",
            "direction", "biome", "biomes", "itemcomponent", "datacomponenttype", "teamoption", "bossbarflag", "equipmentSlot", "attributetype",
            "registrykey", "advancement", "memory", "minecraftparticle");
    private static final Set<String> OBJECT_NON_GENERIC = Set.of(
            "treetype", "bukkittreetype", "biome", "tagkey", "structure", "structuretype", "textcomp",
            "namespacedkey", "resourcepackstate", "property", "valued", "node", "classinfo",
            "playerconnection", "audience", "machineproperty", "statistic", "heightmap", "spawncategory",
            "recipechoice", "bound", "bossbar", "worldcreator", "itemflag", "equipmentslot", "structuretemplate");
    private static Object safe(Function<String, Object> f, String s) { try { return f.apply(s); } catch (RuntimeException e) { return null; } }

    // ---- conversions ----
    public static List<Object> list(Object o) {
        if (o == null) return new ArrayList<>();
        if (o instanceof List<?> l) return new ArrayList<>(l);
        if (o instanceof Object[] a) return new ArrayList<>(Arrays.asList(a));
        List<Object> r = new ArrayList<>(1); r.add(o); return r;
    }

    public static String str(Object o) {
        if (o == null) return "<none>";
        if (o instanceof String s) return s;
        if (o instanceof Number n) return num(n.doubleValue());
        if (o instanceof Boolean b) return b ? "true" : "false";
        if (o instanceof Timespan t) return t.toString();
        if (o instanceof Date d) return d.toString();
        if (o instanceof List<?> l) return join(new ArrayList<>(l));
        for (var f : STRINGIFIERS) { String s = f.apply(o); if (s != null) return s; }
        return o.toString();
    }
    public static String key(Object o) {
        for (var f : KEYERS) { String s = f.apply(o); if (s != null) return s; }
        return str(o);
    }
    public static String join(List<Object> l) {
        if (l.isEmpty()) return "<none>";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) sb.append(i == l.size() - 1 ? " and " : ", ");
            sb.append(str(l.get(i)));
        }
        return sb.toString();
    }
    public static String num(double d) {
        if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
        String s = String.format(Locale.ROOT, "%.2f", d);
        s = s.replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }
    public static double toNum(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof Timespan t) return t.ticks();
        if (o instanceof Boolean b) return b ? 1 : 0;
        if (o instanceof String s) { try { return Double.parseDouble(s.trim()); } catch (NumberFormatException ignored) {} }
        throw new SkriptException("Expected a number but got " + (o == null ? "nothing" : "'" + str(o) + "'"));
    }
    public static boolean truthy(Object o) { return o instanceof Boolean b ? b : o != null; }

    public static boolean equal(Object a, Object b) {
        if (a == null || b == null) return a == b;
        if (a instanceof Number x && b instanceof Number y) return x.doubleValue() == y.doubleValue();
        if (a instanceof String x && b instanceof String y) return x.equalsIgnoreCase(y);
        return a.equals(b);
    }
    /** Numeric/string ordering, or null if not comparable. */
    public static Integer compare(Object a, Object b) {
        if ((a instanceof Number || a instanceof Timespan) && (b instanceof Number || b instanceof Timespan))
            return Double.compare(toNum(a), toNum(b));
        if (a instanceof Date x && b instanceof Date y) return Long.compare(x.millis(), y.millis());
        if (a instanceof String x && b instanceof String y) return x.compareToIgnoreCase(y);
        return null;
    }

    public static Object add(Object a, Object b) {
        if (a == null) a = (b instanceof String) ? "" : (b instanceof Timespan ? new Timespan(0) : (Object) 0.0);
        if (a instanceof Date d && b instanceof Timespan t) return new Date(d.millis() + t.ticks() * 50);
        if (a instanceof Timespan t && b instanceof Date d) return new Date(d.millis() + t.ticks() * 50);
        if (a instanceof Timespan x && b instanceof Timespan y) return new Timespan(x.ticks + y.ticks);
        if (a instanceof String || b instanceof String) return str(a) + str(b);
        return toNum(a) + toNum(b);
    }
    public static Object sub(Object a, Object b) {
        if (a == null) a = 0.0;
        if (a instanceof Date d && b instanceof Timespan t) return new Date(d.millis() - t.ticks() * 50);
        if (a instanceof Date d && b instanceof Date e) return new Timespan(Math.abs(d.millis() - e.millis()) / 50);
        if (a instanceof Timespan x && b instanceof Timespan y) return new Timespan(Math.max(0, x.ticks - y.ticks));
        return toNum(a) - toNum(b);
    }

    // ---- timespans ----
    private static final Pattern TS = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(ticks?|seconds?|secs?|minutes?|mins?|hours?|days?|t|s|m|h|d)\\b", Pattern.CASE_INSENSITIVE);

    public static Timespan timespan(String s) {
        String t = s.trim();
        if (t.isEmpty()) return null;
        if (t.regionMatches(true, 0, "an ", 0, 3)) t = "1 " + t.substring(3);
        else if (t.regionMatches(true, 0, "a ", 0, 2)) t = "1 " + t.substring(2);
        else if (!Character.isDigit(t.charAt(0))) return null;
        // Normalize commas and standalone "and" without regex (regex replaceAll could backtrack on long text).
        StringBuilder norm = new StringBuilder();
        for (String tok : t.replace(',', ' ').trim().split("\\s+")) {
            if (tok.isEmpty() || tok.equalsIgnoreCase("and")) continue;
            if (norm.length() > 0) norm.append(' ');
            norm.append(tok);
        }
        t = norm.toString();
        if (t.isEmpty() || !Character.isDigit(t.charAt(0))) return null;
        Matcher m = TS.matcher(t);
        int pos = 0; double ticks = 0;
        while (pos < t.length()) {
            m.region(pos, t.length());
            if (!m.lookingAt()) return null;
            double n = Double.parseDouble(m.group(1));
            char u = Character.toLowerCase(m.group(2).charAt(0));
            double mult = switch (u) {
                case 't' -> 1;
                case 's' -> 20; case 'm' -> 1200; case 'h' -> 72000; case 'd' -> 1728000; default -> 1;
            };
            ticks += n * mult;
            pos = m.end();
            while (pos < t.length() && Character.isWhitespace(t.charAt(pos))) pos++;
        }
        return new Timespan(Math.round(ticks));
    }
}
