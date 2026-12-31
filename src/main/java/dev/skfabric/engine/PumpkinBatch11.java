package dev.skfabric.engine;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.*;

/**
 * Pumpkin catalog batch 11 (pure engine; no Minecraft types, tested under JDK 21).
 * Language constructs: key/value for-each (367), do-while (370), catch runtime errors (369),
 * filter-to-match (373), halt-for (047), assert (541), debug-effect/-condition (556),
 * runnables (536/549), using/auto-reload structures (362/366). Plus list/string expressions
 * (243, 278, 340) and test helpers (548, 555).
 */
public final class PumpkinBatch11 {
    private PumpkinBatch11() {}

    /** Experiments a script declared with `using ...`, per script name. */
    public static final Map<String, Set<String>> EXPERIMENTS = new HashMap<>();
    /** Scripts that declared `auto reload`. */
    public static final Set<String> AUTO_RELOAD = new HashSet<>();
    public static void recordExperiment(String script, String name) { EXPERIMENTS.computeIfAbsent(script, k -> new LinkedHashSet<>()).add(name.replaceFirst("(?i)^(the\\s+)?experiment\\s+", "").trim()); }
    public static void markAutoReload(String script) { AUTO_RELOAD.add(script); }

    /** `new runnable`: a counter that `run runnable` invokes. */
    public static final class RunnableBox implements Runnable {
        public int runs; public Runnable action;
        @Override public void run() { runs++; if (action != null) action.run(); }
        @Override public String toString() { return "runnable"; }
    }

    static Predicate<Ctx> and(Predicate<Ctx> a, Predicate<Ctx> b) { return a == null ? b : a.and(b); }

    private static final Pattern VAR = Pattern.compile("\\{[^}]*\\}");
    private static final String FOR = "^(?:for(?:\\s+each)?|loop)\\s+";

    // ------------------------------------------------------------------ sections
    static boolean section(Parser p, Parser.Node n, String body, List<Block.Stmt> out) {
        if (PumpkinBatch14.spawnSection(p, n, body, out)) return true;
        if (SkriptNativeSyntax.section(p, n, body, out)) return true;
        Matcher m;
        // 367-02: for each [key] {_k}, [value] {_v} in list   (also "and")
        m = Pattern.compile(FOR + "(?:(?:key|index)\\s+)?(\\{[^}]*\\})\\s*(?:,|\\s+and)\\s*(?:value\\s+)?(\\{[^}]*\\})\\s+in\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
        if (m.matches()) { out.add(forEach(p, n, m.group(1), m.group(2), m.group(3))); return true; }
        // 367-01: for each key {_k} in list
        m = Pattern.compile(FOR + "(?:key|index)\\s+(\\{[^}]*\\})\\s+in\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
        if (m.matches()) { out.add(forEach(p, n, m.group(1), null, m.group(2))); return true; }
        // 367-00: for each [value] {_v} in list
        m = Pattern.compile(FOR + "(?:value\\s+)?(\\{[^}]*\\})\\s+in\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
        if (m.matches()) { out.add(forEach(p, n, null, m.group(1), m.group(2))); return true; }

        // 370: [do] while <cond>
        m = Pattern.compile("^do\\s+while\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
        if (m.matches()) { out.add(Block.doWhile(p.cond(m.group(1)), p.block(n.kids()))); return true; }

        // 369: catch [run[ ]time] error[s]
        if (body.matches("(?i)catch(\\s+run\\s*time)?\\s+errors?")) {
            Block inner = p.block(n.kids());
            out.add((c, next) -> {
                c.ev.remove("last-runtime-error");
                boolean[] sync = {true}, fin = {false};
                try { inner.run(c, () -> { fin[0] = true; if (!sync[0]) next.run(); }); }
                catch (SkriptException e) { c.ev.put("last-runtime-error", String.valueOf(e.getMessage())); sync[0] = false; next.run(); return; }
                sync[0] = false;
                if (fin[0]) next.run();
            });
            return true;
        }

        // 373: filter <list> to match [any|all]
        m = Pattern.compile("^filter\\s+(.+?)\\s+to\\s+match(?:\\s+(any|all))?$", Pattern.CASE_INSENSITIVE).matcher(body);
        if (m.matches()) {
            Expr target = p.expr(m.group(1), "object");
            if (!target.changeable()) throw new SkriptException("Can only filter a variable or property");
            List<Predicate<Ctx>> conds = new ArrayList<>();
            for (Parser.Node k : n.kids()) {
                try { conds.add(p.cond(k.text())); }
                catch (SkriptException e) { throw new SkriptException("line " + k.line() + ": " + e.getMessage()); }
            }
            if (conds.isEmpty()) throw new SkriptException("'filter' needs at least one condition below it");
            final boolean any = "any".equalsIgnoreCase(m.group(2));
            out.add((c, next) -> {
                Object prev = c.ev.get("input"); List<Object> kept = new ArrayList<>();
                for (Object o : new ArrayList<>(target.all(c))) {
                    c.ev.put("input", o);
                    boolean ok = !any;
                    for (Predicate<Ctx> pr : conds) { boolean r = pr.test(c); if (any && r) { ok = true; break; } if (!any && !r) { ok = false; break; } }
                    if (ok) kept.add(o);
                }
                if (prev == null) c.ev.remove("input"); else c.ev.put("input", prev);
                target.change(c, Expr.Mode.SET, kept);
                next.run();
            });
            return true;
        }
        return false;
    }

    private static Block.Stmt forEach(Parser p, Parser.Node n, String keyVar, String valVar, String src) {
        Expr source = p.expr(src.trim(), "object");
        Expr kv = keyVar == null ? null : p.expr(keyVar, "object"), vv = valVar == null ? null : p.expr(valVar, "object");
        for (Expr e : new Expr[]{kv, vv}) if (e != null && !e.changeable()) throw new SkriptException("The loop variable must be a variable");
        Block body = p.block(n.kids());
        Block.Stmt assign = (c, nx) -> {
            if (kv != null) kv.change(c, Expr.Mode.SET, Types.list(c.ev.get("loop-index")));
            if (vv != null) vv.change(c, Expr.Mode.SET, Types.list(c.ev.get("loop-value")));
            nx.run();
        };
        Block wrapped = new Block(List.of(assign, (c, nx) -> body.run(c, nx)));
        return Block.loop(source, wrapped);
    }

    // ------------------------------------------------------------------ statements
    static boolean statement(Parser p, Parser.Node n, String t, List<Block.Stmt> out) {
        Matcher m;
        if (PumpkinBatch13.statement(p, n, t, out)) return true;
        // 047: halt [for] <timespan>
        m = Pattern.compile("^halt(?:\\s+for)?\\s+(?!thread\\b)(.+)$", Pattern.CASE_INSENSITIVE).matcher(t);
        if (m.matches()) { out.add(Block.waitFor(p.expr(m.group(1), "timespan"))); return true; }

        // 541: assert [unsafely] <cond> [to fail] [with [error] "msg"[, expected [value] X, [and] (received|got) [value] Y]]
        m = Pattern.compile("^assert(?:\\s+unsafely)?\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(t);
        if (m.matches()) {
            String rest = m.group(1), condText = rest, errText = null, expText = null, gotText = null;
            int w = lastTopLevel(rest, " with ");
            if (w > 0) {
                String tail = rest.substring(w + 6).trim().replaceFirst("(?i)^error\\s+", "");
                if (tail.startsWith("\"")) {
                    condText = rest.substring(0, w);
                    Matcher em = Pattern.compile("^(\"(?:[^\"]|\"\")*\")(?:\\s*,\\s*expected(?:\\s+value)?\\s+(.+?)\\s*,\\s*(?:and\\s+)?(?:received|got)(?:\\s+value)?\\s+(.+))?$", Pattern.CASE_INSENSITIVE).matcher(tail);
                    if (!em.matches()) throw new SkriptException("Bad assert message: " + tail);
                    errText = em.group(1); expText = em.group(2); gotText = em.group(3);
                }
            }
            boolean toFail = false;
            Matcher tf = Pattern.compile("^(.+?)\\s+to\\s+fail$", Pattern.CASE_INSENSITIVE).matcher(condText.trim());
            if (tf.matches()) { toFail = true; condText = tf.group(1); }
            final Predicate<Ctx> cond = p.cond(condText.trim());
            final Expr err = errText == null ? null : p.expr(errText, "string");
            final Expr exp = expText == null ? null : p.expr(expText, "object"), got = gotText == null ? null : p.expr(gotText, "object");
            final boolean fail = toFail; final String src = condText.trim();
            out.add((c, nx) -> {
                if (cond.test(c) == fail) {
                    StringBuilder sb = new StringBuilder("Assertion failed: ").append(err == null ? src + (fail ? " was expected to fail" : "") : Types.str(err.one(c)));
                    if (exp != null) sb.append(" (expected ").append(Types.str(exp.one(c))).append(", got ").append(Types.str(got.one(c))).append(')');
                    throw new SkriptException(p.where(n.line()) + sb);
                }
                nx.run();
            });
            return true;
        }

        // 556: debug-effect <effect> / debug-condition <condition>
        m = Pattern.compile("^debug-effect\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(t);
        if (m.matches()) {
            Block inner = p.block(List.of(new Parser.Node(n.line(), m.group(1), List.of()))); String src = m.group(1);
            out.add((c, nx) -> inner.run(c, () -> { PumpkinBatch10.debugSink.accept("[debug-effect] ran: " + src); nx.run(); }));
            return true;
        }
        m = Pattern.compile("^debug-condition\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(t);
        if (m.matches()) {
            Predicate<Ctx> cond = p.cond(m.group(1)); String src = m.group(1);
            out.add((c, nx) -> { PumpkinBatch10.debugSink.accept("[debug-condition] " + src + " = " + cond.test(c)); nx.run(); });
            return true;
        }
        return PumpkinBatch15.statement(p, n, t, out);
    }

    private static int lastTopLevel(String s, String sep) {
        int last = -1; boolean q = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') q = !q;
            else if (!q && s.regionMatches(true, i, sep, 0, sep.length())) last = i;
        }
        return last;
    }

    // ------------------------------------------------------------------ registrations
    private static String s(Expr e, Ctx c) { Object o = e.one(c); return o == null ? null : Types.str(o); }

    public static void register() {
        // ---- record 536/549: runnables ----
        Syntax.expr("[a[n]] new runnable", a -> Expr.fn(c -> new RunnableBox()));
        Syntax.effect("run runnable %object%", (c, a) -> {
            Object o = a[0].one(c);
            if (o instanceof Runnable r) r.run(); else throw new SkriptException("Expected a runnable but got " + Types.str(o));
        });
        // ---- record 548 / 555: test helpers ----
        Syntax.expr("test string literal %string%", a -> Expr.fn(c -> s(a[0], c)));
        Syntax.cond("running junit", (c, a) -> false);

        // ---- record 243: positions / indices of a value within a list ----
        for (String which : new String[]{"first", "last"}) {
            boolean first = which.equals("first");
            Syntax.expr("[the] " + which + " position of [[the] value] %objects% in %objects%", a -> Expr.fn(c -> position(a[0], a[1], c, first)));
            Syntax.expr("[the] " + which + " (index|indices|indexes) of [[the] value] %objects% in %objects%", a -> Expr.fn(c -> indexKey(a[0], a[1], c, first)));
        }
        Syntax.expr("[the] [all] positions of [[the] value] %objects% in %objects%", a -> c -> allPositions(a[0], a[1], c, false));
        Syntax.expr("[the] all (indices|indexes) of [[the] value] %objects% in %objects%", a -> c -> allPositions(a[0], a[1], c, true));

        // ---- record 278: upper/lower/title case ----
        Syntax.expr("%strings% in upper[ ]case", a -> c -> mapS(a[0].all(c), x -> x.toUpperCase(Locale.ROOT)));
        Syntax.expr("upper[ ]case %strings%", a -> c -> mapS(a[0].all(c), x -> x.toUpperCase(Locale.ROOT)));
        Syntax.expr("%strings% in lower[ ]case", a -> c -> mapS(a[0].all(c), x -> x.toLowerCase(Locale.ROOT)));
        Syntax.expr("lower[ ]case %strings%", a -> c -> mapS(a[0].all(c), x -> x.toLowerCase(Locale.ROOT)));
        for (boolean strict : new boolean[]{false, true}) {
            String q = strict ? "strict " : "lenient ";
            Syntax.expr("%strings% in " + q + "(proper|title)[ ]case", a -> c -> mapS(a[0].all(c), x -> title(x, strict)));
            Syntax.expr(q + "(proper|title)[ ]case %strings%", a -> c -> mapS(a[0].all(c), x -> title(x, strict)));
        }
        Syntax.expr("%strings% in (proper|title)[ ]case", a -> c -> mapS(a[0].all(c), x -> title(x, false)));
        Syntax.expr("(proper|title)[ ]case %strings%", a -> c -> mapS(a[0].all(c), x -> title(x, false)));

        // ---- record 340: indices of a list (remaining catalog variants) ----
        Syntax.expr("[(the|all [[of] the])] (indexes|indices) of %objects%", a -> c -> { List<String> k = a[0].keys(c); return k == null ? new ArrayList<>() : new ArrayList<Object>(k); });
        Syntax.expr("[sorted] (indices|indexes) of %objects% in ascending order", a -> c -> sortedKeys(a[0], c, false));
        Syntax.expr("[sorted] (indices|indexes) of %objects% in descending order", a -> c -> sortedKeys(a[0], c, true));
        for (String t : new String[]{"%objects%", "%~objects%"})
            Syntax.exprDetailed("[sorted] (indices|indexes) of " + t + " in (ascending|1¦descending) order", (a, src) -> c -> sortedKeys(a[0], c, src.toLowerCase(Locale.ROOT).contains("descending")));

        // ---- record 243 combined forms: first / last / all positions and indices of a value ----
        Syntax.exprDetailed("[the] [1:first|2:last|3:all] (position[mult:s]|mult:indices|index[mult:es]) of [[the] value] %strings% in %string%", (a, src) -> {
            String q = src.toLowerCase(Locale.ROOT); boolean all = q.contains("all") || !(q.contains("first") || q.contains("last"));
            return Expr.fn(c -> {
                String hay = s(a[1], c); if (hay == null) return List.of();
                List<Object> out = new ArrayList<>();
                for (Object nv : a[0].all(c)) {
                    String n = Types.str(nv); if (n.isEmpty()) continue;
                    List<Integer> hits = new ArrayList<>(); for (int i = hay.indexOf(n); i >= 0; i = hay.indexOf(n, i + 1)) hits.add(i);
                    if (!all && !hits.isEmpty()) { int i = q.contains("last") ? hits.get(hits.size() - 1) : hits.get(0); out.add((double) (i + 1)); }
                    else for (int i : hits) out.add((double) (i + 1));
                }
                return out;
            });
        });
        Syntax.exprDetailed("[the] [1:first|2:last|3:all] position[mult:s] of [[the] value] %objects% in %~objects%", (a, src) -> {
            String q = src.toLowerCase(Locale.ROOT); boolean all = q.contains("all") || !(q.contains("first") || q.contains("last")); boolean first = !q.contains("last");
            return Expr.fn(c -> all ? (Object) allPositions(a[0], a[1], c, false) : position(a[0], a[1], c, first));
        });
        Syntax.exprDetailed("[the] [1:first|2:last|3:all] (mult:indices|index[mult:es]) of [[the] value] %objects% in %~objects%", (a, src) -> {
            String q = src.toLowerCase(Locale.ROOT); boolean all = q.contains("all") || !(q.contains("first") || q.contains("last")); boolean first = !q.contains("last");
            return Expr.fn(c -> all ? (Object) allPositions(a[0], a[1], c, true) : indexKey(a[0], a[1], c, first));
        });
    }

    private static List<Object> sortedKeys(Expr e, Ctx c, boolean desc) {
        List<Object> vals = e.all(c); List<String> keys = e.keys(c);
        if (keys == null || keys.size() != vals.size()) return new ArrayList<>();
        Integer[] idx = new Integer[vals.size()]; for (int i = 0; i < idx.length; i++) idx[i] = i;
        Comparator<Integer> cmp = (x, y) -> { Integer r = Types.compare(vals.get(x), vals.get(y)); return r == null ? 0 : r; };
        Arrays.sort(idx, desc ? cmp.reversed() : cmp);
        List<Object> out = new ArrayList<>(); for (int i : idx) out.add(keys.get(i)); return out;
    }

    private static List<Object> mapS(List<Object> in, java.util.function.UnaryOperator<String> f) {
        List<Object> out = new ArrayList<>(in.size()); for (Object o : in) if (o != null) out.add(f.apply(Types.str(o))); return out;
    }

    /** Capitalises the first letter of each whitespace/hyphen separated word; strict also lowercases the rest. */
    static String title(String x, boolean strict) {
        StringBuilder sb = new StringBuilder(x.length()); boolean start = true;
        for (int i = 0; i < x.length(); ) {
            int cp = x.codePointAt(i); i += Character.charCount(cp);
            if (Character.isWhitespace(cp) || cp == '-' || cp == '_') { start = true; sb.appendCodePoint(cp); continue; }
            sb.appendCodePoint(start ? Character.toTitleCase(cp) : strict ? Character.toLowerCase(cp) : cp); start = false;
        }
        return sb.toString();
    }

    private static List<Integer> hits(Expr needle, Expr hay, Ctx c) {
        List<Object> ns = needle.all(c), hs = hay.all(c); List<Integer> out = new ArrayList<>();
        if (ns.isEmpty()) return out;
        for (int i = 0; i < hs.size(); i++) for (Object n : ns) if (Types.equal(hs.get(i), n)) { out.add(i); break; }
        return out;
    }
    /** A lone text value is searched as a substring (record 243 string variant); anything else is a list search. */
    private static boolean text(Expr needle, Expr hay, Ctx c) {
        List<Object> h = hay.all(c); return !hay.isList() && h.size() == 1 && h.get(0) instanceof String && needle.one(c) != null;
    }
    private static List<Integer> textHits(Expr needle, Expr hay, Ctx c) {
        String h = (String) hay.one(c), n = Types.str(needle.one(c)); List<Integer> out = new ArrayList<>();
        if (n.isEmpty()) return out;
        for (int i = h.indexOf(n); i >= 0; i = h.indexOf(n, i + 1)) out.add(i);
        return out;
    }
    private static Object position(Expr needle, Expr hay, Ctx c, boolean first) {
        if (text(needle, hay, c)) { List<Integer> t = textHits(needle, hay, c); return t.isEmpty() ? null : (Object) (double) ((first ? t.get(0) : t.get(t.size() - 1)) + 1); }
        List<Integer> h = hits(needle, hay, c); if (h.isEmpty()) return null;
        return (double) ((first ? h.get(0) : h.get(h.size() - 1)) + 1);
    }
    private static Object indexKey(Expr needle, Expr hay, Ctx c, boolean first) {
        if (text(needle, hay, c)) return position(needle, hay, c, first);
        List<Integer> h = hits(needle, hay, c); if (h.isEmpty()) return null;
        int i = first ? h.get(0) : h.get(h.size() - 1); List<String> keys = hay.keys(c);
        return keys != null && keys.size() == hay.all(c).size() ? (Object) keys.get(i) : (Object) (double) (i + 1);
    }
    private static List<Object> allPositions(Expr needle, Expr hay, Ctx c, boolean asKeys) {
        if (text(needle, hay, c)) { List<Object> o = new ArrayList<>(); for (int i : textHits(needle, hay, c)) o.add((double) (i + 1)); return o; }
        List<Integer> h = hits(needle, hay, c); List<Object> out = new ArrayList<>(); List<String> keys = hay.keys(c);
        boolean keyed = asKeys && keys != null && keys.size() == hay.all(c).size();
        for (int i : h) out.add(keyed ? (Object) keys.get(i) : (Object) (double) (i + 1));
        return out;
    }
}
