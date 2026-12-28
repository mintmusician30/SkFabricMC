package dev.skfabric.engine;

import java.util.*;

public final class Exprs {
    private Exprs() {}

    /** a, b and c */
    public static final class ListE implements Expr {
        final List<Expr> parts;
        public ListE(List<Expr> p) { parts = p; }
        public List<Object> all(Ctx c) { List<Object> r = new ArrayList<>(); for (Expr e : parts) r.addAll(e.all(c)); return r; }
        public boolean isList() { return true; }
    }

    /** "text %expr% more" with %% as a literal percent. */
    public static final class Str implements Expr {
        final List<Object> segs;
        public Str(List<Object> s) { segs = s; }
        public List<Object> all(Ctx c) {
            StringBuilder sb = new StringBuilder();
            for (Object o : segs) {
                if (o instanceof String s) sb.append(s);
                else sb.append(Types.join(((Expr) o).all(c)));
            }
            return List.of(sb.toString());
        }
    }

    /** {var}, {_local}, {list::*}, {list::%x%} */
    public static final class Var implements Expr {
        final List<Object> parts; final boolean local, list;
        public Var(List<Object> parts, boolean local, boolean list) { this.parts = parts; this.local = local; this.list = list; }
        String name(Ctx c) {
            StringBuilder sb = new StringBuilder();
            for (Object o : parts) sb.append(o instanceof String s ? s : Types.key(((Expr) o).one(c)));
            return sb.toString();
        }
        Vars.MapStore store(Ctx c) { return local ? c.locals : Vars.GLOBAL; }
        public boolean isList() { return list; }
        public boolean changeable() { return true; }
        @Override public List<String> keys(Ctx c) {
            if (!list) return null;
            String p = name(c) + "::"; List<String> out = new ArrayList<>();
            for (String k : store(c).keys(p)) out.add(k.substring(p.length()));
            return out;
        }
        /** Replaces a list variable with the given values under the given keys (used by `set ... to keyed ...`). */
        public void setKeyed(Ctx c, List<String> keys, List<Object> v) {
            String n = name(c); Vars.MapStore s = store(c);
            s.clear(n + "::");
            for (int i = 0; i < v.size(); i++) s.set(n + "::" + keys.get(i), v.get(i));
        }
        /** Removes every element equal to one of v, keeping the remaining keys intact. */
        public void removeAll(Ctx c, List<Object> v) {
            if (!list) { change(c, Mode.REMOVE, v); return; }
            String n = name(c); Vars.MapStore s = store(c);
            for (String k : s.keys(n + "::")) for (Object o : v) if (Types.equal(s.get(k), o)) { s.set(k, null); break; }
        }
        public List<Object> all(Ctx c) {
            String n = name(c);
            if (list) return store(c).list(n + "::");
            return Types.list(store(c).get(n));
        }
        public void change(Ctx c, Mode m, List<Object> v) {
            String n = name(c); Vars.MapStore s = store(c);
            switch (m) {
                case SET -> {
                    if (list) { s.clear(n + "::"); for (int i = 0; i < v.size(); i++) s.set(n + "::" + (i + 1), v.get(i)); }
                    else s.set(n, v.isEmpty() ? null : v.get(0));
                }
                case ADD -> {
                    if (list) { int idx = s.nextIndex(n + "::"); for (Object o : v) s.set(n + "::" + idx++, o); }
                    else { Object cur = s.get(n); for (Object o : v) cur = Types.add(cur, o); s.set(n, cur); }
                }
                case REMOVE -> {
                    if (list) {
                        for (Object o : v) for (String k : s.keys(n + "::")) if (Types.equal(s.get(k), o)) { s.set(k, null); break; }
                    } else { Object cur = s.get(n); for (Object o : v) cur = Types.sub(cur, o); s.set(n, cur); }
                }
                case DELETE -> { s.set(n, null); if (list) s.clear(n + "::"); else s.clear(n + "::"); }
            }
        }
    }

    /** property of target */
    /** A priority property that falls back to a registered expression when the property gives nothing for the object. */
    public static final class PropFirst implements Expr {
        final Expr prop, alt;
        public PropFirst(Expr prop, Expr alt) { this.prop = prop; this.alt = alt; }
        public boolean changeable() { return prop.changeable() || (alt != null && alt.changeable()); }
        public List<Object> all(Ctx c) { List<Object> r = prop.all(c); return r.isEmpty() && alt != null ? alt.all(c) : r; }
        public boolean isList() { return prop.isList(); }
        public void change(Ctx c, Mode m, List<Object> v) {
            // A priority property that has no value for this target (e.g. `title` on a scoreboard) must let the specific expression handle the change.
            if (prop.all(c).isEmpty() && alt != null && alt.changeable()) alt.change(c, m, v);
            else prop.change(c, m, v);
        }
    }
    public static final class Prop implements Expr {
        final Props.Def d; final Expr target;
        public Prop(Props.Def d, Expr t) { this.d = d; target = t; }
        public boolean changeable() { return d.set() != null; }
        public List<Object> all(Ctx c) {
            List<Object> r = new ArrayList<>();
            for (Object o : target.all(c)) { Object v = d.get().apply(o); if (v != null) r.addAll(Types.list(v)); }
            return r;
        }
        public boolean isList() { return target.isList(); }
        public void change(Ctx c, Mode m, List<Object> v) {
            if (d.set() == null) throw new SkriptException("'" + d.name() + "' can't be changed");
            for (Object o : target.all(c)) {
                switch (m) {
                    case SET -> d.set().accept(o, v.isEmpty() ? null : v.get(0));
                    case DELETE -> d.set().accept(o, null);
                    case ADD -> { Object cur = d.get().apply(o); for (Object x : v) cur = Types.add(cur, x); d.set().accept(o, cur); }
                    case REMOVE -> { Object cur = d.get().apply(o); for (Object x : v) cur = Types.sub(cur, x); d.set().accept(o, cur); }
                }
            }
        }
    }

    // ---- event values ----
    private static final Map<String, String> ALIAS = new HashMap<>();
    private static final Set<String> LISTY = Set.of("drops", "arguments");
    private static final Set<String> KNOWN = new HashSet<>();
    static {
        for (String k : new String[]{"player", "victim", "attacker", "shooter", "projectile", "entity", "block", "item", "world",
                "location", "damage", "final-damage", "cause", "message", "command", "arguments", "slot", "inventory",
                "click-action", "drops", "format", "from", "to", "sender", "text", "motd", "max-players", "xp", "level",
                "vehicle", "target", "tool", "weather", "cursor-item", "clicked-item", "reason", "arg-1", "arg-2", "arg-3", "arg-4", "arg-5", "arg-6",
                "input", "recipe", "result", "title", "old-level", "new-level", "old-gamemode", "new-gamemode", "hand", "bobber", "state", "button",
                "hopper", "source", "destination", "transfer-direction", "old-state"})
            KNOWN.add(k);
        ALIAS.put("clicked-block", "block"); ALIAS.put("clicked-entity", "entity"); ALIAS.put("damage-cause", "cause");
        ALIAS.put("final-damage", "damage"); ALIAS.put("event-damage", "damage"); ALIAS.put("chat-format", "format");
        ALIAS.put("argument", "arguments"); ALIAS.put("args", "arguments"); ALIAS.put("event-arguments", "arguments");
        ALIAS.put("clicked-item", "item"); ALIAS.put("event-slot", "slot");
    }

    /** Set by the Minecraft layer: derives `event-location` from the event's block/entity/player when the event set none. */
    public static volatile java.util.function.Function<Ctx, Object> locationFallback;

    public static String eventKey(String s) {
        String k = s.trim().toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-');
        if (k.startsWith("loop-")) {
            // loop-value-2 / loop-player-1: Skript numbers nested loops from the OUTERMOST (1) inwards
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("loop-([a-z]+)-(\\d+)").matcher(k);
            if (m.matches()) return (m.group(1).equals("index") ? "loop-index-" : "loop-value-") + m.group(2);
            return "loop-value".equals(k) || k.equals("loop-index") ? k : "loop-value";
        }
        if (k.startsWith("arg-") && k.length() > 4 && !Character.isDigit(k.charAt(4))) return k; // arg-player etc.
        if (k.startsWith("argument-")) k = "arg-" + k.substring(9);
        boolean explicitEvent = k.startsWith("event-") && k.length() > 6 && s.trim().matches("(?i)event-[a-z0-9_-]+");
        if (k.startsWith("event-")) k = k.substring(6);
        k = ALIAS.getOrDefault(k, k);
        // Pumpkin record 246 `event-<.+>`: any explicit event-<name> reads that event value (empty when the event did not set it).
        return KNOWN.contains(k) || k.startsWith("arg-") || explicitEvent ? k : null;
    }

    public static final class Ev implements Expr {
        final String key;
        public Ev(String k) { key = k; }
        public boolean isList() { return LISTY.contains(key); }
        public boolean changeable() { return true; }
        public List<Object> all(Ctx c) {
            Object v = c.ev.get(key);
            if (v == null && key.equals("location") && locationFallback != null) v = locationFallback.apply(c);   // record 318
            return Types.list(v);
        }
        @SuppressWarnings("unchecked")
        public void change(Ctx c, Mode m, List<Object> v) {
            switch (m) {
                case SET -> c.ev.put(key, isList() ? new ArrayList<>(v) : (v.isEmpty() ? "" : v.get(0)));
                case DELETE -> { if (isList()) c.ev.put(key, new ArrayList<>()); else c.ev.remove(key); }
                case ADD -> {
                    if (isList()) { List<Object> l = Types.list(c.ev.get(key)); l.addAll(v); c.ev.put(key, l); }
                    else { Object cur = c.ev.get(key); for (Object o : v) cur = Types.add(cur, o); c.ev.put(key, cur); }
                }
                case REMOVE -> {
                    if (isList()) { List<Object> l = Types.list(c.ev.get(key)); for (Object o : v) l.removeIf(x -> Types.equal(x, o)); c.ev.put(key, l); }
                    else { Object cur = c.ev.get(key); for (Object o : v) cur = Types.sub(cur, o); c.ev.put(key, cur); }
                }
            }
        }
    }

    public static final class Arith implements Expr {
        final char op; final Expr l, r;
        public Arith(char op, Expr l, Expr r) { this.op = op; this.l = l; this.r = r; }
        public List<Object> all(Ctx c) {
            Object a = l.one(c), b = r.one(c);
            if (a == null && b == null) return List.of();
            Object res = switch (op) {
                case '+' -> Types.add(a, b);
                case '-' -> Types.sub(a, b);
                case '*' -> (a instanceof Types.Timespan t) ? new Types.Timespan(Math.round(t.ticks() * Types.toNum(b))) : (Object) (Types.toNum(a) * Types.toNum(b));
                case '/' -> { double d = Types.toNum(b); if (d == 0) yield Double.NaN; yield (a instanceof Types.Timespan t) ? new Types.Timespan(Math.round(t.ticks() / d)) : (Object) (Types.toNum(a) / d); }
                case 'f' -> { double d = Types.toNum(b); yield d == 0 ? (Object) Double.NaN : (Object) Math.floor(Types.toNum(a) / d); }
                case 'm' -> { double d = Types.toNum(b); yield d == 0 ? (Object) Double.NaN : (Object) (((Types.toNum(a) % d) + d) % d); }
                case '^' -> Math.pow(Types.toNum(a), Types.toNum(b));
                default -> throw new SkriptException("bad operator " + op);
            };
            return List.of(res);
        }
    }

    public static final class Call implements Expr {
        final String name; final List<Expr> args;
        public Call(String n, List<Expr> a) { name = n; args = a; }
        public boolean isList() { return true; }
        private Func function(Ctx c) {
            String key = name.toLowerCase(Locale.ROOT);
            Func f = Bus.FUNCS.get(key);
            if (f == null && !key.contains("::")) {
                String namespace = Bus.META.getOrDefault(c.script, Map.of()).getOrDefault("namespace", "").trim();
                if (!namespace.isEmpty()) f = Bus.FUNCS.get((namespace + "::" + key).toLowerCase(Locale.ROOT));
            }
            return f;
        }
        private List<List<Object>> values(Ctx c) {
            List<List<Object>> av = new ArrayList<>();
            for (Expr e : args) av.add(e.all(c));
            return av;
        }
        public List<Object> all(Ctx c) {
            Func f = function(c);
            if (f == null) {
                List<Object> r = JavaFunctions.call(name, values(c));
                if (r == null) r = Builtins.call(name, values(c));
                if (r == null) throw new SkriptException("Unknown function '" + name + "'");
                return r;
            }
            return f.call(values(c));
        }
        public void statement(Ctx c, Runnable next) {
            Func f = function(c);
            if (f == null) { all(c); next.run(); return; }
            f.callAsync(values(c), c, next);
        }
    }
}
