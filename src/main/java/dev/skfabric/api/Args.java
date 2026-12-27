package dev.skfabric.api;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;

import java.util.*;

/**
 * Typed, null-safe access to the arguments a script passed to an addon syntax. Index {@code i} is the i-th
 * {@code %placeholder%} of the pattern, counting from 0 (tagged/mode groups are not counted).
 */
public final class Args {
    private final Ctx ctx; private final Expr[] exprs;
    public Args(Ctx ctx, Expr[] exprs) { this.ctx = Objects.requireNonNull(ctx); this.exprs = exprs == null ? new Expr[0] : exprs; }

    /** The raw execution context (event values, local variables). */
    public Ctx context() { return ctx; }
    public int count() { return exprs.length; }
    public Expr expr(int i) { return i >= 0 && i < exprs.length ? exprs[i] : null; }
    /** True when the (optional) argument was present in the script and produced at least one value. */
    public boolean has(int i) { Expr e = expr(i); return e != null && !e.all(ctx).isEmpty(); }

    /** All values of an argument; empty when it was omitted. */
    public List<Object> list(int i) { Expr e = expr(i); return e == null ? List.of() : e.all(ctx); }
    /** The first value of an argument, or null. */
    public Object object(int i) { Expr e = expr(i); return e == null ? null : e.one(ctx); }

    public String string(int i) { Object o = object(i); return o == null ? null : Types.str(o); }
    public String string(int i, String def) { String s = string(i); return s == null ? def : s; }
    public double number(int i) {
        Object o = object(i);
        if (o == null) throw new SkriptException("Missing number argument " + (i + 1));
        return Types.toNum(o);
    }
    public double number(int i, double def) { return has(i) ? number(i) : def; }
    public int integer(int i) { return (int) Math.round(number(i)); }
    public int integer(int i, int def) { return has(i) ? integer(i) : def; }
    public boolean bool(int i) { return Types.truthy(object(i)); }
    public boolean bool(int i, boolean def) { return has(i) ? bool(i) : def; }
    public Types.Timespan timespan(int i) {
        Object o = object(i);
        if (o instanceof Types.Timespan t) return t;
        if (o instanceof Number n) return new Types.Timespan(Math.round(n.doubleValue() * 20));
        if (o == null) return null;
        throw new SkriptException("Argument " + (i + 1) + " is not a timespan: '" + Types.str(o) + "'");
    }
    /** Values of an argument that are instances of {@code type} (others are skipped). */
    public <T> List<T> of(int i, Class<T> type) {
        List<T> out = new ArrayList<>();
        for (Object o : list(i)) if (type.isInstance(o)) out.add(type.cast(o));
        return out;
    }
    /** First value that is an instance of {@code type}, or null. */
    public <T> T first(int i, Class<T> type) { for (Object o : list(i)) if (type.isInstance(o)) return type.cast(o); return null; }
    /** Writes an event value so later script lines can read it as {@code event-<key>}. */
    public Args put(String key, Object value) { ctx.set(key, value); return this; }
}
