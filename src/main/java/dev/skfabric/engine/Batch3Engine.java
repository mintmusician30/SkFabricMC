package dev.skfabric.engine;

import java.util.*;

/**
 * Batch 3, engine layer: recursive size, vector length aliases, timespan unit details and
 * try/catch sections. Pure Java, covered by Batch3EngineTest.
 */
public final class Batch3Engine {
    private Batch3Engine() {}

    static long leaves(Object o, int depth) {
        if (depth > 64) return 1;
        if (o instanceof Collection<?> col) { long n = 0; for (Object x : col) n += leaves(x, depth + 1); return n; }
        if (o instanceof Map<?, ?> m) { long n = 0; for (Object x : m.values()) n += leaves(x, depth + 1); return n; }
        if (o != null && o.getClass().isArray() && !o.getClass().getComponentType().isPrimitive()) { long n = 0; for (Object x : (Object[]) o) n += leaves(x, depth + 1); return n; }
        return o == null ? 0 : 1;
    }

    /** Skript's timespan breakdown: year = 365 days, month = 30 days; each unit is the remainder after the larger units. */
    static double detail(long ticks, String unit) {
        long ms = Math.abs(ticks) * 50L, sec = ms / 1000;
        long years = sec / (365L * 86400); sec -= years * 365L * 86400;
        long months = sec / (30L * 86400); sec -= months * 30L * 86400;
        long weeks = sec / (7L * 86400); sec -= weeks * 7L * 86400;
        long days = sec / 86400; sec -= days * 86400;
        long hours = sec / 3600; sec -= hours * 3600;
        long minutes = sec / 60; sec -= minutes * 60;
        return switch (unit) {
            case "year" -> years; case "month" -> months; case "week" -> weeks; case "day" -> days;
            case "hour" -> hours; case "minute" -> minutes; case "second" -> sec;
            default -> (Math.abs(ticks) % 20);   // tick
        };
    }

    public static void register() {
        Syntax.expr("[the] recursive (amount|number|size) of %objects%", a -> Expr.fn(c -> { long n = 0; for (Object o : a[0].all(c)) n += leaves(o, 0); return (double) n; }));
        for (String p : new String[]{"[the] (vector|standard|normal) length[s] of %objects%", "%objects%'[s] (vector|standard|normal) length[s]"})
            Syntax.expr(p, a -> c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) if (o instanceof Types.Vector v) out.add(v.length());
                return out;
            });
        // the unit lives in the matched source text, so register one pattern per unit
        for (String u : new String[]{"tick", "second", "minute", "hour", "day", "week", "month", "year"}) {
            Syntax.expr("%objects%'[s] " + u + "s", a -> Expr.fn(c -> {
                Object o = a[0].one(c);
                return o instanceof Types.Timespan t ? (Object) detail(t.ticks(), u) : null;
            }));
        }
    }

    /**
     * {@code try:} followed by an optional sibling {@code catch:}. A runtime error inside the try block stops it,
     * stores the message for {@code last caught error} and runs the catch block; without a catch block the error is swallowed.
     * Returns the index of the last node consumed (the catch node when there is one).
     */
    static int tryCatch(Parser p, List<Parser.Node> ns, int i, List<Block.Stmt> out) {
        Parser.Node n = ns.get(i);
        Block inner = p.block(n.kids());
        Block handler = null; int last = i;
        if (i + 1 < ns.size() && ns.get(i + 1).text().trim().equalsIgnoreCase("catch:")) { handler = p.block(ns.get(i + 1).kids()); last = i + 1; }
        final Block onError = handler;
        out.add((c, next) -> {
            c.ev.remove("last-runtime-error");
            boolean[] sync = {true}, fin = {false};
            try { inner.run(c, () -> { fin[0] = true; if (!sync[0]) next.run(); }); }
            catch (SkriptException e) {
                c.ev.put("last-runtime-error", String.valueOf(e.getMessage())); sync[0] = false;
                if (onError != null) onError.run(c, next); else next.run();
                return;
            }
            sync[0] = false;
            if (fin[0]) next.run();
        });
        return last;
    }

    /**
     * {@code variables:} structure: each child is {@code {name} = value}; the default is stored only when the variable has no
     * value yet, so values loaded from disk or set by earlier runs win. Defaults are evaluated once, at script load.
     */
    static void variables(Parser p, Parser.Node n) {
        for (Parser.Node k : n.kids()) {
            String t = k.text().trim();
            int close = t.indexOf('}');
            int eq = close < 0 ? -1 : t.indexOf('=', close);
            if (!t.startsWith("{") || eq < 0) throw new SkriptException("line " + k.line() + ": expected '{variable} = value' in the variables section");
            try {
                Expr target = p.expr(t.substring(0, eq).trim(), "object");
                Expr value = p.expr(t.substring(eq + 1).trim(), "object");
                Ctx c = new Ctx();
                if (!target.changeable()) throw new SkriptException("'" + t.substring(0, eq).trim() + "' is not a variable");
                if (target.all(c).isEmpty()) target.change(c, Expr.Mode.SET, new ArrayList<>(value.all(c)));
            } catch (SkriptException e) {
                throw new SkriptException(e.getMessage().startsWith("line ") ? e.getMessage() : "line " + k.line() + ": " + e.getMessage());
            }
        }
    }
}
