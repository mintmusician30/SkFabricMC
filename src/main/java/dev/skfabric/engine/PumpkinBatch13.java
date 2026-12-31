package dev.skfabric.engine;

import java.util.*;
import java.util.function.Predicate;
import java.util.regex.*;

/**
 * Pumpkin catalog batch 13 (pure engine): higher-order list expressions (196 `that match [..]`, 213 `transformed/mapped`,
 * 275 `reduced/folded`), `transform` effect (069), script-uses conditions (134), and typed list picks (233, 264).
 * Inside the bracketed body the current element is `input`; reductions also expose the running value as `result`.
 */
public final class PumpkinBatch13 {
    private PumpkinBatch13() {}

    private static final String[][] OPS = {
            {" that match ", "f"}, {" where ", "f"}, {" transformed using ", "m"}, {" transformed with ", "m"}, {" mapped using ", "m"}, {" mapped with ", "m"},
            {" reduced to ", "r"}, {" reduced with ", "r"}, {" reduced by ", "r"}, {" folded to ", "r"}, {" folded with ", "r"}, {" folded by ", "r"}};

    private static String unwrap(String rhs) {
        rhs = rhs.trim();
        if (rhs.length() >= 2 && ((rhs.startsWith("[") && rhs.endsWith("]")) || (rhs.startsWith("(") && rhs.endsWith(")")))) return lambda(rhs.substring(1, rhs.length() - 1).trim());
        return null;
    }

    /** Skript 2.10 writes the lambda variables as bare `_input` / `_result`; the engine keeps them as `input` / `result`. */
    static String lambda(String body) {
        return body.replaceAll("(?<![{\\w:])_(input|result|index)(?![\\w}])", "$1");
    }

    static Expr higherOrder(Parser p, String s) {
        for (String[] op : OPS) {
            int i = Parser.indexOfTop(s, op[0], 0);
            if (i <= 0) continue;
            String body = unwrap(s.substring(i + op[0].length()));
            if (body == null || body.isEmpty()) continue;
            Expr src;
            try { src = p.tryExpr(s.substring(0, i).trim(), "object"); } catch (SkriptException e) { continue; }
            if (src == null) continue;
            switch (op[1]) {
                case "f" -> { Predicate<Ctx> pr = lambdaCond(p, body); return list(c -> filter(src, pr, c)); }
                case "m" -> { Expr f = lambdaExpr(p, body); return list(c -> map(src, f, c)); }
                default -> { Expr f = lambdaExpr(p, body); return new Expr() {
                    public List<Object> all(Ctx c) { return Types.list(reduce(src, f, c)); } }; }
            }
        }
        return null;
    }

    private interface Fn { List<Object> run(Ctx c); }
    private static Expr list(Fn f) { return new Expr() { public boolean isList() { return true; } public List<Object> all(Ctx c) { return f.run(c); } }; }

    private static List<Object> filter(Expr src, Predicate<Ctx> pr, Ctx c) {
        List<Object> out = new ArrayList<>(); Object prev = c.ev.get("input");
        try { for (Object o : src.all(c)) { c.ev.put("input", o); if (pr.test(c)) out.add(o); } } finally { restore(c, "input", prev); }
        return out;
    }
    static List<Object> map(Expr src, Expr f, Ctx c) {
        List<Object> out = new ArrayList<>(); Object prev = c.ev.get("input");
        try { for (Object o : src.all(c)) { c.ev.put("input", o); out.addAll(f.all(c)); } } finally { restore(c, "input", prev); }
        return out;
    }
    /** Folds left starting from the first element (an empty list reduces to nothing). */
    private static Object reduce(Expr src, Expr f, Ctx c) {
        List<Object> in = src.all(c); if (in.isEmpty()) return null;
        Object pi = c.ev.get("input"), pr = c.ev.get("result"), pa = c.ev.get("reduced-value"), acc = in.get(0);
        try { for (int i = 1; i < in.size(); i++) { c.ev.put("input", in.get(i)); c.ev.put("result", acc); c.ev.put("reduced-value", acc); acc = f.one(c); } }
        finally { restore(c, "input", pi); restore(c, "result", pr); restore(c, "reduced-value", pa); }
        return acc;
    }
    private static void restore(Ctx c, String k, Object v) { if (v == null) c.ev.remove(k); else c.ev.put(k, v); }

    /** 069: (transform|map) <list variable> (using|with) <expr>. */
    static boolean statement(Parser p, Parser.Node n, String t, List<Block.Stmt> out) {
        Matcher m = Pattern.compile("^(?:transform|map)\\s+(.+?)\\s+(?:using|with)\\s+(.+)$", Pattern.CASE_INSENSITIVE).matcher(t);
        if (!m.matches()) return false;
        Expr target = p.expr(m.group(1), "object");
        if (!target.changeable()) throw new SkriptException("Can only transform a variable or property");
        Expr f = lambdaExpr(p, unwrapOr(m.group(2)));
        out.add((c, nx) -> { target.change(c, Expr.Mode.SET, map(target, f, c)); nx.run(); });
        return true;
    }
    private static String unwrapOr(String s) { String u = unwrap(s); return u == null ? s : u; }
    private static Expr lambdaExpr(Parser p, String body) {
        try { return p.expr(body, "object"); }
        catch (SkriptException e) {
            String b = body.trim();
            if (b.matches("[A-Za-z_][A-Za-z0-9_-]*")) return Expr.constant(b);
            throw e;
        }
    }
    private static Predicate<Ctx> lambdaCond(Parser p, String body) {
        try { return p.cond(body); }
        catch (SkriptException e) {
            String b = body.trim();
            if (b.matches("[A-Za-z_][A-Za-z0-9_-]*")) return c -> true;
            throw e;
        }
    }

    private static Predicate<Object> typeTest(String word) {
        return switch (word.toLowerCase(Locale.ROOT)) {
            case "text", "texts", "string", "strings" -> o -> o instanceof String;
            case "number", "numbers" -> o -> o instanceof Number;
            case "integer", "integers" -> o -> o instanceof Number x && x.doubleValue() == Math.rint(x.doubleValue());
            case "boolean", "booleans" -> o -> o instanceof Boolean;
            default -> o -> true;
        };
    }

    public static void register() {
        // ---- record 134: scripts using experiments ----
        Syntax.cond("%script% is using %strings%", (c, a) -> using(a[0], a[1], c, true));
        Syntax.cond("%scripts% are using %strings%", (c, a) -> using(a[0], a[1], c, true));
        Syntax.cond("%script% is(n't| not) using %strings%", (c, a) -> using(a[0], a[1], c, false));
        Syntax.cond("%scripts% are(n't| not) using %strings%", (c, a) -> using(a[0], a[1], c, false));

        // ---- record 233: random element of a given type; 264: all elements of a given type ----
        for (String w : new String[]{"text", "string", "number", "integer", "boolean", "object"}) {
            Predicate<Object> test = typeTest(w);
            Syntax.expr("[a[n]] random " + w + " [out] of %objects%", a -> Expr.fn(c -> {
                List<Object> ok = new ArrayList<>(); for (Object o : a[0].all(c)) if (test.test(o)) ok.add(o);
                return ok.isEmpty() ? null : ok.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(ok.size())); }));
        }
        for (String w : new String[]{"strings", "texts", "numbers", "integers", "booleans", "values"}) {
            Predicate<Object> test = typeTest(w);
            Syntax.expr("[the] " + w + " (within|in) %objects%", a -> c -> { List<Object> ok = new ArrayList<>(); for (Object o : a[0].all(c)) if (test.test(o)) ok.add(o); return ok; });
        }
    }

    private static boolean using(Expr scripts, Expr names, Ctx c, boolean want) {
        List<Object> ss = scripts.all(c), ns = names.all(c); if (ss.isEmpty() || ns.isEmpty()) return false;
        for (Object s : ss) {
            Set<String> have = PumpkinBatch11.EXPERIMENTS.getOrDefault(Types.str(s), Set.of());
            for (Object n : ns) { boolean h = have.stream().anyMatch(x -> x.equalsIgnoreCase(Types.str(n))); if (h != want) return false; }
        }
        return true;
    }
}
