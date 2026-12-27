package dev.skfabric.engine;

import java.util.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Pumpkin catalog batch 10 (pure engine, no Minecraft types, tested under JDK 21):
 * record 357 split with options, 340 indices, 250 "N times", runtime-error access, debug effects,
 * and event aliases onto existing live channels. Language constructs (do while, for each, catch
 * runtime errors, assert, local function, auto reload, using, aliases/example) live in Parser/Block.
 */
public final class PumpkinBatch10 {
    private PumpkinBatch10() {}
    /** Sink for the debug effect; defaults to stdout. */
    public static volatile Consumer<String> debugSink = System.out::println;

    private static String s(Expr e, Ctx c) { Object o = e.one(c); return o == null ? null : Types.str(o); }

    /** Registered before the broad fallback patterns, from CoreSyntax.registerBasics(). */
    public static void register() {
        // ---- record 357: split with case-sensitivity / trailing-empty options (explicit combos; Pat drops tags) ----
        String delim = " (at|using|by) [[the] delimiter] %string%";
        String trail = " without [the] trailing [empty] (string|text)";
        String cs = " with case sensitivity";
        for (boolean csOn : new boolean[]{true, false}) for (boolean noTrail : new boolean[]{true, false}) {
            String suffix = (csOn ? cs : "") + (noTrail ? trail : "");
            final boolean fCs = csOn, fTr = !noTrail;
            Syntax.expr("split %string%" + delim + suffix, a -> c -> split(s(a[0], c), s(a[1], c), fCs, false, fTr));
            Syntax.expr("%string% split" + delim + suffix, a -> c -> split(s(a[0], c), s(a[1], c), fCs, false, fTr));
        }
        for (boolean noTrail : new boolean[]{true, false}) {
            String suffix = noTrail ? trail : "";
            final boolean fTr = !noTrail;
            Syntax.expr("regex split %string%" + delim + suffix, a -> c -> split(s(a[0], c), s(a[1], c), true, true, fTr));
            Syntax.expr("regex %string% split" + delim + suffix, a -> c -> split(s(a[0], c), s(a[1], c), true, true, fTr));
        }

        // ---- record 340: indices of a (keyed) list ----
        Syntax.expr("%objects%'[s] (indexes|indices)", a -> c -> { List<String> k = a[0].keys(c); return k == null ? new ArrayList<>() : new ArrayList<Object>(k); });
        Syntax.expr("[sorted] %objects%'[s] (indices|indexes) in ascending order", a -> c -> sortedKeys(a[0], c, false));
        Syntax.expr("[sorted] %objects%'[s] (indices|indexes) in descending order", a -> c -> sortedKeys(a[0], c, true));
        for (String t : new String[]{"%objects%", "%~objects%"})
            Syntax.exprDetailed("[sorted] " + t + "'[s] (indices|indexes) in (ascending|1¦descending) order", (a, src) -> c -> sortedKeys(a[0], c, src.toLowerCase(Locale.ROOT).contains("descending")));

        // ---- caught runtime error (set by `catch runtime errors:`) ----
        Syntax.expr("[the] last [caught] [run[ ]time] error", a -> Expr.fn(c -> c.get("last-runtime-error")));

        // ---- record 556: debug effects ----
        Syntax.effect("debug verbose %objects%", (c, a) -> debugSink.accept("[debug:verbose] " + Types.join(a[0].all(c))));
        Syntax.effect("debug %objects%", (c, a) -> debugSink.accept("[debug] " + Types.join(a[0].all(c))));
    }

    /** Registered last (broad patterns that must not shadow specific ones), from CoreSyntax.registerFallbacks(). */
    public static void registerFallbacks() {
        // record 250: "N times" -> 1..N (capped)
        Syntax.expr("%number% time[s]", a -> c -> {
            int n = (int) Math.min(10_000, Math.max(0, Types.toNum(a[0].one(c))));
            List<Object> r = new ArrayList<>(n); for (int i = 1; i <= n; i++) r.add((double) i); return r;
        });
    }

    /** Event aliases onto live channels. Unfiltered variants only. */
    public static void registerEvents() {
        Syntax.event("projectile hit", "projectile collide", null);   // record 449
        Syntax.event("world load", "world load[ing]", null);          // record 531 (unfiltered)
        Syntax.event("world unload", "world unload[ing]", null);      // record 530 (unfiltered)
        Syntax.event("server start", "server (enable|start[up])", null); // record 505
        Syntax.event("server stop", "server (disable|shut[ ]down)", null);
    }

    static List<Object> split(String text, String delimiter, boolean caseSensitive, boolean regex, boolean keepTrailing) {
        List<Object> out = new ArrayList<>();
        if (text == null || delimiter == null) return out;
        String[] parts;
        if (delimiter.isEmpty() && !regex) {
            parts = text.codePoints().mapToObj(cp -> new String(Character.toChars(cp))).toArray(String[]::new);
        } else {
            Pattern p;
            try { p = Pattern.compile(regex ? delimiter : Pattern.quote(delimiter), caseSensitive ? 0 : Pattern.CASE_INSENSITIVE); }
            catch (java.util.regex.PatternSyntaxException e) { throw new SkriptException("Invalid regular expression: " + e.getDescription()); }
            parts = p.split(text, -1);
        }
        int end = parts.length;
        if (!keepTrailing) while (end > 0 && parts[end - 1].isEmpty()) end--;
        for (int i = 0; i < end; i++) out.add(parts[i]);
        return out;
    }

    private static List<Object> sortedKeys(Expr e, Ctx c, boolean desc) {
        List<Object> vals = e.all(c); List<String> keys = e.keys(c);
        if (keys == null || keys.size() != vals.size()) return new ArrayList<>();
        Integer[] idx = new Integer[vals.size()]; for (int i = 0; i < idx.length; i++) idx[i] = i;
        Comparator<Integer> cmp = (x, y) -> { Integer r = Types.compare(vals.get(x), vals.get(y)); return r == null ? 0 : r; };
        Arrays.sort(idx, desc ? cmp.reversed() : cmp);
        List<Object> out = new ArrayList<>(); for (int i : idx) out.add(keys.get(i)); return out;
    }
}
