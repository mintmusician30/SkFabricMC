package dev.skfabric.engine;

import java.util.*;
import java.util.function.BiPredicate;

/**
 * Engine half of the "new syntax additions" set: run/execute %executable%, keyed/indexed, lead (leash) drop control, firework /
 * tree / disturbance effects with directions, banner-pattern items, and the vehicle block collision and block can build check events.
 * Everything here is pure Java and unit tested; the Minecraft layer (AdditionalMinecraft + mixins) plugs real game behaviour into
 * {@link #hooks}, {@link #blockMatcher} and {@link #bannerItem} and writes the event keys these syntaxes read.
 * {@link #register()} is called from registerBasics(); {@link #registerLate()} from registerFallbacks() so the broad leading verbs
 * (grow/create/launch/make) never hide an older, more specific pattern.
 */
public final class AdditionalSyntax {
    private AdditionalSyntax() {}

    // ------------------------------------------------------------------ types
    /** A reference to a named function (script function, Java-registered function or builtin). Resolved when it runs. */
    public record Executable(String name) { @Override public String toString() { return "function " + name; } }
    /** One firework explosion description (RGB ints). */
    public record FireworkSpec(String shape, List<Integer> colors, List<Integer> fade, boolean trail, boolean flicker) {}
    /** A banner pattern type such as creeper or flower. */
    public record BannerPatternType(String name) { @Override public String toString() { return name; } }

    /** Minecraft-side behaviour for the effects that need game objects. The defaults refuse to run, so a missing layer is a clear error, never a silent no-op. */
    public interface Hooks {
        void growTree(String type, Object location);
        void launchFirework(List<FireworkSpec> effects, Object location, int duration);
        void senseDisturbance(Object entity, Object location);
    }
    private static SkriptException noLayer(String what) { return new SkriptException(what + " needs the Minecraft layer"); }
    public static volatile Hooks hooks = new Hooks() {
        public void growTree(String type, Object location) { throw noLayer("Growing a tree"); }
        public void launchFirework(List<FireworkSpec> effects, Object location, int duration) { throw noLayer("Launching a firework"); }
        public void senseDisturbance(Object entity, Object location) { throw noLayer("A disturbance"); }
    };
    /** Does a block (event value) match one of the item/blockdata specs of an event filter? The Minecraft layer replaces this. */
    public static volatile BiPredicate<Object, List<Object>> blockMatcher = (block, specs) -> {
        String b = norm(Types.str(block));
        for (Object s : specs) if (b.equals(norm(Types.str(s)))) return true;
        return false;
    };
    /** Turns a banner pattern type into an item. The Minecraft layer replaces this with a real ItemStack. */
    public static volatile java.util.function.Function<BannerPatternType, Object> bannerItem = t -> t.name() + " banner pattern";

    private static String norm(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replace("minecraft:", "").replace(' ', '_'); }

    // ------------------------------------------------------------------ directions
    private static final Map<String, double[]> DIRS = new LinkedHashMap<>();
    static {
        DIRS.put("above", new double[]{0, 1, 0}); DIRS.put("up", new double[]{0, 1, 0}); DIRS.put("upward", new double[]{0, 1, 0}); DIRS.put("upwards", new double[]{0, 1, 0});
        DIRS.put("below", new double[]{0, -1, 0}); DIRS.put("down", new double[]{0, -1, 0}); DIRS.put("downward", new double[]{0, -1, 0}); DIRS.put("downwards", new double[]{0, -1, 0});
        DIRS.put("north", new double[]{0, 0, -1}); DIRS.put("south", new double[]{0, 0, 1}); DIRS.put("east", new double[]{1, 0, 0}); DIRS.put("west", new double[]{-1, 0, 0});
    }
    /** Offset of a direction value (a word such as "above"/"north", or a vector). Throws on anything else. */
    static double[] offsetOf(Object dir) {
        if (dir instanceof Types.Vector v) return new double[]{v.x(), v.y(), v.z()};
        double[] d = dir == null ? null : DIRS.get(Types.str(dir).toLowerCase(Locale.ROOT).trim());
        if (d == null) throw new SkriptException("Unknown direction: " + (dir == null ? "<none>" : Types.str(dir)));
        return d;
    }
    private static List<Object> shifted(Expr locs, Ctx c, double[] d) {
        List<Object> out = new ArrayList<>();
        for (Object l : locs.all(c)) {
            Object r = PumpkinBatch17.shift.apply(l, d[0], d[1], d[2]);
            if (r == null) throw new SkriptException("Expected a location, got " + Types.str(l));
            out.add(r);
        }
        if (out.isEmpty()) throw new SkriptException("No location given");
        return out;
    }
    private static final String[][] WORD_DIRS = {{"above", "0,1,0"}, {"below", "0,-1,0"}, {"north of", "0,0,-1"}, {"south of", "0,0,1"}, {"east of", "1,0,0"}, {"west of", "-1,0,0"}};
    private static double[] vec(String s) { String[] p = s.split(","); return new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2])}; }

    /** Registers `base` once with the literal catalogue slot and once per spelled-out direction word ("above", "north of" ...). The slot token is %DL%. */
    private static void directed(String base, DirEff f) {
        Syntax.effect(base.replace("%DL%", "%directions% %locations%"), (c, a) -> {
            // the catalogue slot: the direction is parsed as a direction value, the locations follow it
            Expr dir = a[a.length - 2], locs = a[a.length - 1];
            double[] d = offsetOf(dir.one(c));
            f.run(c, a, shifted(locs, c, d));
        });
        for (String[] w : WORD_DIRS) {
            double[] d = vec(w[1]);
            Syntax.effect(base.replace("%DL%", w[0] + " %locations%"), (c, a) -> f.run(c, a, shifted(a[a.length - 1], c, d)));
        }
    }
    @FunctionalInterface private interface DirEff { void run(Ctx c, Expr[] a, List<Object> locations); }

    // ------------------------------------------------------------------ resolvers
    private static final Map<String, Integer> COLORS = new LinkedHashMap<>();
    static {
        COLORS.put("white", 0xF9FFFE); COLORS.put("orange", 0xF9801D); COLORS.put("magenta", 0xC74EBD); COLORS.put("light blue", 0x3AB3DA);
        COLORS.put("yellow", 0xFED83D); COLORS.put("lime", 0x80C71F); COLORS.put("pink", 0xF38BAA); COLORS.put("gray", 0x474F52); COLORS.put("grey", 0x474F52);
        COLORS.put("light gray", 0x9D9D97); COLORS.put("light grey", 0x9D9D97); COLORS.put("cyan", 0x169C9C); COLORS.put("purple", 0x8932B8);
        COLORS.put("blue", 0x3C44AA); COLORS.put("brown", 0x835432); COLORS.put("green", 0x5E7C16); COLORS.put("red", 0xB02E26); COLORS.put("black", 0x1D1D21);
    }
    /** Parses text like "large red ball", "red and blue star with trail and flicker", "green creeper fading to white". Null when it is not a firework effect. */
    public static FireworkSpec parseFirework(String text) {
        String t = text.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+(firework\\s+)?effect$", "").replace(",", " and ");
        if (t.isEmpty()) return null;
        String main = t, fadePart = "";
        int fi = t.indexOf(" fading to "); if (fi >= 0) { main = t.substring(0, fi); fadePart = t.substring(fi + 11); }
        boolean trail = false, flicker = false;
        String flagless = main;
        if (flagless.matches(".*\\b(with|and)\\s+(a\\s+)?trail\\b.*") || flagless.matches(".*\\btrail\\b.*")) trail = true;
        if (flagless.matches(".*\\b(flicker|twinkle)\\b.*")) flicker = true;
        flagless = flagless.replaceAll("\\b(with|and)\\s+(a\\s+)?(trail|flicker|twinkle)\\b", " ").replaceAll("\\b(trail|flicker|twinkle)\\b", " ");
        String shape = null;
        for (String w : new String[]{"star", "creeper", "burst"}) if (flagless.matches(".*\\b" + w + "\\b.*")) { shape = w; flagless = flagless.replaceFirst("\\b" + w + "\\b", " "); break; }
        boolean large = flagless.matches(".*\\blarge\\b.*");
        if (shape == null) { shape = large ? "large_ball" : "small_ball"; flagless = flagless.replaceFirst("\\bball\\b", " "); }
        flagless = flagless.replaceAll("\\b(large|small)\\b", " ");
        List<Integer> colors = colorsOf(flagless);
        if (colors == null || colors.isEmpty()) return null;
        List<Integer> fade = fadePart.isBlank() ? List.of() : colorsOf(fadePart);
        if (fade == null) return null;
        return new FireworkSpec(shape, colors, fade, trail, flicker);
    }
    private static List<Integer> colorsOf(String s) {
        List<Integer> out = new ArrayList<>();
        String rest = " " + s.replaceAll("\\band\\b", " ").replaceAll("\\s+", " ").trim() + " ";
        boolean progress = true;
        while (progress && !rest.isBlank()) {
            progress = false;
            for (var e : COLORS.entrySet().stream().sorted((x, y) -> y.getKey().length() - x.getKey().length()).toList()) {
                int i = rest.indexOf(" " + e.getKey() + " ");
                if (i == 0) { out.add(e.getValue()); rest = rest.substring(e.getKey().length() + 1); progress = true; break; }
            }
            if (!progress && !rest.isBlank()) {
                String trimmed = rest.stripLeading();
                if (trimmed.isEmpty()) break;
                if (trimmed.length() != rest.length()) { rest = " " + trimmed; continue; }
                return null;   // unknown word
            }
        }
        return out;
    }
    private static final Map<String, String> BANNER = new LinkedHashMap<>();
    static {
        for (String n : new String[]{"creeper", "skull", "flower", "mojang", "globe", "piglin", "flow", "guster", "field masoned", "bordure indented"}) BANNER.put(n, n);
        BANNER.put("thing", "mojang");
    }
    static BannerPatternType bannerOf(String text) {
        String t = text.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+(banner\\s+)?pattern$", "").replace('_', ' ');
        String n = BANNER.get(t);
        return n == null ? null : new BannerPatternType(n);
    }

    // ------------------------------------------------------------------ registration
    public static void register() {
        Types.resolver("executable", t -> {
            String n = t.trim();
            if (!n.matches("[A-Za-z_][A-Za-z0-9_:]*")) return null;
            return functionExists(n) ? new Executable(n) : null;
        });
        Types.resolver("directions|direction", t -> { String s = t.toLowerCase(Locale.ROOT).trim(); return DIRS.containsKey(s) ? (Object) s : null; });
        Types.resolver("fireworkeffects|fireworkeffect", t -> parseFirework(t));
        Types.resolver("bannerpatterntypes|bannerpatterntype|*bannerpatterntypes", t -> bannerOf(t));

        // ---- run / execute %executable% [with arguments ...]
        for (String verb : new String[]{"run", "execute"}) {
            Syntax.effect(verb + " %executable% [arguments:with arg[ument]s %-objects%]", (c, a) -> {
                if (a[0] instanceof Exprs.Call) throw new SkriptException("Expected a function reference, not a function call (use `function named \"name\"` or the plain name)");
                Object v = a[0].one(c);
                Executable e = v instanceof Executable x ? x : v instanceof String s && !s.isBlank() ? new Executable(s.trim()) : null;
                if (e == null) throw new SkriptException("Expected a function to run but got " + (v == null ? "nothing" : Types.str(v)));
                if (!functionExists(e.name())) throw new SkriptException("Unknown function '" + e.name() + "'");
                SkriptNativeSyntax.callNamed(e.name(), a[1], c);
            });
        }
        Syntax.expr("[the] (function|executable) named %string%", a -> Expr.fn(c -> { Object s = a[0].one(c); return s == null ? null : new Executable(Types.str(s).trim()); }));
        Syntax.expr("[the] result[plural:s] of [running|executing] %executable% [arguments:with arg[ument]s %-objects%]", a -> c -> {
            if (a[0] instanceof Exprs.Call) throw new SkriptException("Expected a function reference, not a function call");
            Object value = a[0].one(c);
            Executable executable = value instanceof Executable e ? e : value instanceof String s && !s.isBlank() ? new Executable(s.trim()) : null;
            if (executable == null) throw new SkriptException("Expected a function to run");
            if (!functionExists(executable.name())) throw new SkriptException("Unknown function '" + executable.name() + "'");
            List<Object> result = SkriptNativeSyntax.callNamed(executable.name(), a.length > 1 ? a[1] : null, c);
            return result == null ? new ArrayList<>() : result;
        });

        // Catalog 319: a directional location/position, optionally relative to an explicit base location.
        // Let the full relative-location syntax (number of blocks + base location) handle forms like "5 blocks in front of <loc>".
        Syntax.exprDetailed("[the] (location|position) %directions% [%location%]", (a, src) -> {
            String low = src == null ? "" : src.toLowerCase(java.util.Locale.ROOT);
            if (low.matches(".*\\d+\\s*block[s]?\\s+(in[ ]front|in front|behind|to the right|to the left|right|left|forward|backward).*")) return null;
            return Expr.fn(c -> {
                Object dir = a[0].one(c);
                Object base = a.length > 1 && a[1] != null ? a[1].one(c) : c.get("location");
                if (base == null) base = c.get("player") != null ? c.get("player") : c.get("entity");
                if (base == null) throw new SkriptException("No base location is available for a directional location");
                double[] d = offsetOf(dir);
                Object shifted = PumpkinBatch17.shift.apply(base, d[0], d[1], d[2]);
                if (shifted == null) throw new SkriptException("Expected a location or entity as the base of a directional location");
                return shifted;
            });
        });
        // Literal direction aliases avoid ambiguity between the optional direction and optional location captures.
        for (String[] d : WORD_DIRS) {
            double[] delta = vec(d[1]);
            String word = d[0].replace(" of", "");
            Syntax.expr("[the] (location|position) " + word + " [of] %location%", a -> Expr.fn(c -> {
                Object shifted = PumpkinBatch17.shift.apply(a[0].one(c), delta[0], delta[1], delta[2]);
                if (shifted == null) throw new SkriptException("Expected a location or entity as the base of a directional location");
                return shifted;
            }));
        }

        // ---- keyed / indexed
        Syntax.expr("(keyed|indexed) %~objects%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { return a[0].all(c); }
            @Override public boolean isList() { return true; }
            @Override public List<String> keys(Ctx c) {
                List<String> k = a[0].keys(c); int n = a[0].all(c).size();
                if (k != null && k.size() == n) return k;
                List<String> out = new ArrayList<>(); for (int i = 1; i <= n; i++) out.add(String.valueOf(i)); return out;
            }
        });

        // `set {list::*} to keyed {other::*}` keeps the source keys (the plain `set` renumbers 1..n, which is existing behaviour and stays)
        Syntax.effect("set %objects% to (keyed|indexed) %~objects%", (c, a) -> {
            List<Object> vals = a[1].all(c); List<String> keys = a[1].keys(c);
            if (keys == null || keys.size() != vals.size()) { keys = new ArrayList<>(); for (int i = 1; i <= vals.size(); i++) keys.add(String.valueOf(i)); }
            if (a[0] instanceof Exprs.Var v && v.isList()) v.setKeyed(c, keys, vals);
            else a[0].change(c, Expr.Mode.SET, vals);
        });

        // ---- lead / leash drop control (state lives in the event context: "lead-drop")
        Syntax.effect("(force|allow) [the] (lead|leash) [item] to drop", (c, a) -> c.ev.put("lead-drop", Boolean.TRUE));
        Syntax.effect("(block|disallow|prevent) [the] (lead|leash) [item] from dropping", (c, a) -> c.ev.put("lead-drop", Boolean.FALSE));
        Syntax.condDetailed("[the] (lead|leash) [item] (will|not:(won't|will not)) (drop|be dropped)", (c, a, src) -> {
            boolean negated = src.toLowerCase(Locale.ROOT).matches(".*\\b(won't|will not)\\b.*");
            boolean drops = Boolean.TRUE.equals(c.get("lead-drop"));
            return negated != drops;
        });

        // ---- unleash reason: the catalogue handler (case 331 in PumpkinContextExpressions) had no registered pattern, so the syntax never parsed
        Syntax.expr("[the] unleash[ing] reason", a -> Expr.fn(c -> c.get("unleash-reason")));

        // ---- explosion yield / radius: the old stub answered "yield" for all three words because it only saw the registered pattern text
        Syntax.expr("[the] explosion yield", a -> Expr.fn(c -> c.get("explosion-yield")));
        Syntax.expr("[the] yield of [the] explosion", a -> Expr.fn(c -> c.get("explosion-yield")));
        Syntax.expr("[the] explosion (radius|size)", a -> Expr.fn(c -> c.get("explosion-radius")));
        Syntax.expr("[the] (radius|size) of [the] explosion", a -> Expr.fn(c -> c.get("explosion-radius")));

        // ---- events
        Syntax.event("vehicle block collision", "vehicle block collision [(with|of) [a[n]] %-itemtypes/blockdatas%]",
                a -> a[0] == null ? null : c -> blockMatcher.test(c.get("block"), a[0].all(c)));
        Syntax.event("block can build", "[block] can build check", a -> null);
    }

    public static void registerLate() {
        // ---- grow / create / generate trees
        directed("(grow|create|generate) [a[n]] tree [of type %treetype%] %DL%", (c, a, locs) -> {
            String type = a[0] == null ? "oak" : Types.str(a[0].one(c)).trim();
            if (type.isEmpty()) throw new SkriptException("Expected a tree type");
            for (Object l : locs) hooks.growTree(type, l);
        });
        directed("(grow|create|generate) %treetype% %DL%", (c, a, locs) -> {
            String type = Types.str(a[0].one(c)).trim();
            if (type.isEmpty()) throw new SkriptException("Expected a tree type");
            for (Object l : locs) hooks.growTree(type, l);
        });
        // ---- fireworks: the catalogue slot is "at %locations%"
        for (String verb : new String[]{"(launch|deploy)", "launch", "deploy"}) {
            String p = verb + " [[a[n]] firework [with effect[s]]] %fireworkeffects% at %locations% [([with] (duration|power)|timed) %number%]";
            Syntax.effect(p, (c, a) -> {
                List<FireworkSpec> specs = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    if (o instanceof FireworkSpec f) specs.add(f);
                    else { FireworkSpec f = o == null ? null : parseFirework(Types.str(o)); if (f == null) throw new SkriptException("Not a firework effect: " + Types.str(o)); specs.add(f); }
                }
                if (specs.isEmpty()) throw new SkriptException("No firework effect given");
                double d = a[2] == null ? 1 : Types.toNum(a[2].one(c));
                if (Double.isNaN(d) || d < 0 || d > 127) throw new SkriptException("Firework duration must be between 0 and 127, got " + Types.num(d));
                List<Object> locs = a[1].all(c);
                if (locs.isEmpty()) throw new SkriptException("No location given");
                for (Object l : locs) hooks.launchFirework(specs, l, (int) d);
            });
        }
        // ---- warden disturbance with a direction (the older `at %location%` form already exists)
        directed("make %livingentities% sense [a[n]] disturbance %DL%", (c, a, locs) -> {
            for (Object e : a[0].all(c)) for (Object l : locs) hooks.senseDisturbance(e, l);
        });
        Syntax.effect("make %livingentities% sense [a[n]] disturbance %direction% %location%", (c, a) -> {
            double[] d = offsetOf(a[1].one(c));
            for (Object e : a[0].all(c)) for (Object l : shifted(a[2], c, d)) hooks.senseDisturbance(e, l);
        });
        // ---- banner pattern items
        Syntax.expr("[a[n]] %*bannerpatterntypes% item[s]", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) {
                BannerPatternType t = o instanceof BannerPatternType b ? b : o == null ? null : bannerOf(Types.str(o));
                if (t == null) throw new SkriptException("Unknown banner pattern: " + Types.str(o));
                out.add(bannerItem.apply(t));
            }
            return out;
        });
    }

    /**
     * Final answer of a `block can build check`: the vanilla result lives in the event value "can-build" (scripts may `set event-can-build to ...`),
     * and `cancel the event` always denies. Cancellation is sticky in the event bus, so it is deliberately not used to grant permission.
     */
    public static boolean canBuildResult(Ctx fired) { return !fired.cancelled && Boolean.TRUE.equals(fired.get("can-build")); }

    private static boolean functionExists(String n) {
        return Bus.FUNCS.containsKey(n.toLowerCase(Locale.ROOT)) || JavaFunctions.exists(n) || Builtins.exists(n);
    }
}
