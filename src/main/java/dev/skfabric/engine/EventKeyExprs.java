package dev.skfabric.engine;

import java.util.*;

/**
 * Event-context expressions that scripts may change and whose new value the Minecraft hook reads back after the event:
 * `projectile force` (shoot), `hatching number` (egg throw) and `exploded blocks` (explosion). Registered before the read-only
 * stubs of PumpkinContextExpressions so these win dispatch. Pure engine code (no Minecraft types).
 */
public final class EventKeyExprs {
    private EventKeyExprs() {}

    private static Object first(Ctx c, String... keys) { for (String k : keys) if (c.get(k) != null) return c.get(k); return null; }

    /** A number stored under {@code keys[0]} (read from the first key that is set). */
    private static Expr number(String what, double min, double max, String... keys) {
        return new Expr() {
            public List<Object> all(Ctx c) { return Types.list(first(c, keys)); }
            public boolean changeable() { return true; }
            public void change(Ctx c, Mode m, List<Object> v) {
                if (first(c, keys) == null) throw new SkriptException("There is no " + what + " in this event");
                double cur = Types.toNum(first(c, keys));
                double d = m == Mode.DELETE ? 0 : v.isEmpty() ? Double.NaN : Types.toNum(v.get(0));
                if (Double.isNaN(d)) throw new SkriptException("Expected a number for the " + what);
                double next = switch (m) { case SET, DELETE -> d; case ADD -> cur + d; case REMOVE -> cur - d; };
                c.set(keys[0], Math.max(min, Math.min(max, next)));
            }
        };
    }

    /** A list stored under {@code key}; elements can be removed or the list cleared/replaced (the hook only honours removals). */
    private static Expr removableList(String what, String key) {
        return new Expr() {
            @SuppressWarnings("unchecked")
            public List<Object> all(Ctx c) { Object raw = c.get(key); return raw instanceof Collection<?> col ? new ArrayList<>((Collection<Object>) col) : Types.list(raw); }
            public boolean isList() { return true; }
            public boolean changeable() { return true; }
            public void change(Ctx c, Mode m, List<Object> v) {
                if (c.get(key) == null) throw new SkriptException("There are no " + what + " in this event");
                List<Object> cur = new ArrayList<>(all(c));
                switch (m) {
                    case DELETE -> cur.clear();
                    case SET -> { cur.clear(); cur.addAll(v); }
                    case REMOVE -> cur.removeIf(x -> v.stream().anyMatch(y -> Types.equal(x, y)));
                    case ADD -> throw new SkriptException("Blocks can only be removed from the " + what + ", not added");
                }
                c.set(key, cur);
            }
        };
    }

    /** Join/quit message: text the join/quit hook sends instead of the vanilla message. */
    private static Expr message(String what, String key) {
        return new Expr() {
            public List<Object> all(Ctx c) { Object v = c.get(key); return v == null ? List.of() : Types.list(v); }
            public boolean changeable() { return true; }
            public void change(Ctx c, Mode m, List<Object> v) {
                if (c.get("player") == null) throw new SkriptException("There is no " + what + " in this event");
                c.set(key, Types.join(v));
            }
        };
    }

    public static void register() {
        Syntax.expr("[the] projectile force", a -> number("projectile force", 0, 1000, "projectile-force", "force"));
        Syntax.expr("[the] hatching number", a -> number("hatching number", 0, 4, "hatching-number"));
        Syntax.expr("[the] exploded blocks", a -> removableList("exploded blocks", "exploded-blocks"));
        Syntax.expr("[the] join message", a -> message("join message", "join-message"));
        Syntax.expr("[the] quit message", a -> message("quit message", "quit-message"));
    }
}
