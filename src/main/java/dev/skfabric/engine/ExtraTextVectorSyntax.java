package dev.skfabric.engine;

import java.util.*;
import java.util.regex.*;

/**
 * Pure-engine syntax from the Skript/SkBee gap list: text replacement expressions, `contents ... contain`, vector components and
 * rotations (expression and effect forms), SkBee weighted lists, text-component helpers (components are plain legacy/&-code text in
 * SkFabric, the Minecraft layer turns them into real chat components when they are sent) and `sleep thread`.
 * Registered late so every older, more specific pattern keeps priority.
 */
public final class ExtraTextVectorSyntax {
    private ExtraTextVectorSyntax() {}

    /** SkBee weighted list: picks elements with probability proportional to their weight. */
    public static final class WeightedList {
        final List<Object> items = new ArrayList<>(); final List<Double> weights = new ArrayList<>();
        public void add(Object o, double w) { items.add(o); weights.add(Math.max(0, w)); }
        public Object pick(Random r) {
            double total = 0; for (double w : weights) total += w;
            if (items.isEmpty() || total <= 0) return null;
            double x = r.nextDouble() * total;
            for (int i = 0; i < items.size(); i++) { x -= weights.get(i); if (x < 0) return items.get(i); }
            return items.get(items.size() - 1);
        }
        @Override public String toString() { return "weighted list " + items; }
    }

    private static String s(Expr e, Ctx c) { return Types.str(e.one(c)); }
    private static double n(Expr e, Ctx c) { return Types.toNum(e.one(c)); }
    private static Types.Vector vec(Object o) { if (o instanceof Types.Vector v) return v; throw new SkriptException("Expected a vector, got " + Types.str(o)); }

    // ------------------------------------------------------------------ vector maths (degrees, Bukkit rotation convention)
    public static Types.Vector rotX(Types.Vector v, double deg) { double r = Math.toRadians(deg), co = Math.cos(r), si = Math.sin(r); return new Types.Vector(v.x(), v.y() * co - v.z() * si, v.y() * si + v.z() * co); }
    public static Types.Vector rotY(Types.Vector v, double deg) { double r = Math.toRadians(deg), co = Math.cos(r), si = Math.sin(r); return new Types.Vector(v.x() * co + v.z() * si, v.y(), -v.x() * si + v.z() * co); }
    public static Types.Vector rotZ(Types.Vector v, double deg) { double r = Math.toRadians(deg), co = Math.cos(r), si = Math.sin(r); return new Types.Vector(v.x() * co - v.y() * si, v.x() * si + v.y() * co, v.z()); }
    /** Rodrigues rotation around an arbitrary axis. */
    public static Types.Vector rotAround(Types.Vector v, Types.Vector axis, double deg) {
        Types.Vector k = axis.normalize(); if (k.length() == 0) return v;
        double r = Math.toRadians(deg), co = Math.cos(r), si = Math.sin(r);
        return v.scale(co).add(k.cross(v).scale(si)).add(k.scale(k.dot(v) * (1 - co)));
    }
    private interface Rot { Types.Vector apply(Types.Vector v, Ctx c); }
    private static Expr mapVectors(Expr src, Rot r) { return c -> { List<Object> o = new ArrayList<>(); for (Object v : src.all(c)) o.add(r.apply(vec(v), c)); return o; }; }
    private static void rotateEffect(Expr target, Ctx c, Rot r) {
        List<Object> o = new ArrayList<>(); for (Object v : target.all(c)) o.add(r.apply(vec(v), c));
        target.change(c, Expr.Mode.SET, o);
    }
    private static Rot axisRot(String ax, Expr ang) {
        return (v, c) -> { double d = n(ang, c); return ax.equals("x") ? rotX(v, d) : ax.equals("y") ? rotY(v, d) : rotZ(v, d); };
    }

    public static void registerLate() {
        // ---- text replacement expressions (case-insensitive like Skript's default)
        for (boolean rx : new boolean[]{true, false}) for (boolean first : new boolean[]{true, false}) {
            String pat = "%strings% where " + (first ? "[the] first instance[s] of " : "[all instances of ]") + (rx ? "regex [pattern[s]] " : "")
                    + "%strings% (is|are) replaced with %string%";
            final boolean frx = rx, ffirst = first;
            Syntax.expr(pat, a -> c -> {
                String rep = s(a[2], c); List<Object> out = new ArrayList<>();
                for (Object hay : a[0].all(c)) {
                    String h = Types.str(hay);
                    for (Object needle : a[1].all(c)) {
                        Pattern p = Pattern.compile(frx ? Types.str(needle) : Pattern.quote(Types.str(needle)), Pattern.CASE_INSENSITIVE);
                        Matcher m = p.matcher(h);
                        String r = frx ? rep : Matcher.quoteReplacement(rep);
                        try { h = ffirst ? m.replaceFirst(r) : m.replaceAll(r); } catch (RuntimeException e) { throw new SkriptException("Invalid replacement: " + e.getMessage()); }
                    }
                    out.add(h);
                }
                return out;
            });
        }
        // ---- contents of X (do not) contain Y: every Y is present in X
        Syntax.cond("contents of %objects% contain %objects%", (c, a) -> { List<Object> h = a[0].all(c); for (Object o : a[1].all(c)) if (h.stream().noneMatch(x -> Types.equal(x, o))) return false; return !a[1].all(c).isEmpty(); });
        Syntax.cond("contents of %objects% (do not|don't) contain %objects%", (c, a) -> { List<Object> h = a[0].all(c); for (Object o : a[1].all(c)) if (h.stream().noneMatch(x -> Types.equal(x, o))) return true; return a[1].all(c).isEmpty(); });

        // ---- vector components and rotation
        for (String ax : new String[]{"x", "y", "z"}) {
            Syntax.expr("%vectors%'[s] [vector] " + ax + " [component[s]]", a -> c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) { Types.Vector t = vec(v); o.add(ax.equals("x") ? t.x() : ax.equals("y") ? t.y() : t.z()); } return o; });
            Syntax.expr("%vectors% rotated around [the] [global] " + ax + "(-| )axis by %number%", a -> mapVectors(a[0], axisRot(ax, a[1])));
            Syntax.effect("rotate %~vectors% around [the] [global] " + ax + "(-| )axis by %number%", (c, a) -> rotateEffect(a[0], c, axisRot(ax, a[1])));
        }
        Syntax.expr("%vectors% rotated around [the] %vector% by %number%", a -> mapVectors(a[0], (v, c) -> rotAround(v, vec(a[1].one(c)), n(a[2], c))));
        Syntax.expr("%vectors% rotated by x %number%, y %number%(, [and]| and) z %number%", a -> mapVectors(a[0], (v, c) -> rotZ(rotY(rotX(v, n(a[1], c)), n(a[2], c)), n(a[3], c))));
        Syntax.effect("rotate %~vectors% around [the] %vector% by %number%", (c, a) -> rotateEffect(a[0], c, (v, cc) -> rotAround(v, vec(a[1].one(cc)), n(a[2], cc))));
        Syntax.effect("rotate %~vectors% by x %number%, y %number%(, [and]| and) z %number%", (c, a) -> rotateEffect(a[0], c, (v, cc) -> rotZ(rotY(rotX(v, n(a[1], cc)), n(a[2], cc)), n(a[3], cc))));

        // ---- SkBee weighted lists
        Syntax.expr("[a[n]] new weighted[ ]list", a -> Expr.fn(c -> new WeightedList()));
        Syntax.effect("add %object% to %weightedlist% with [a[n]] weight [of] %number%", (c, a) -> weighted(a[1], c).add(a[0].one(c), n(a[2], c)));
        Syntax.effect("add %object% with [a[n]] weight [of] %number% to %weightedlist%", (c, a) -> weighted(a[2], c).add(a[0].one(c), n(a[1], c)));
        Syntax.expr("[%-number%] random weighted element[s] (of|from) %weightedlist%", a -> c -> {
            WeightedList w = weighted(a[1], c); int k = a[0] == null ? 1 : (int) n(a[0], c); List<Object> o = new ArrayList<>();
            for (int i = 0; i < Math.min(k, 10_000); i++) { Object x = w.pick(java.util.concurrent.ThreadLocalRandom.current()); if (x != null) o.add(x); }
            return o;
        });

        // ---- text components (plain & text in SkFabric; converted to chat components when sent)
        Syntax.expr("[a[n]] [new] (text|rawtext) component[s] (from|of) %strings%", a -> a[0]);
        for (boolean rx : new boolean[]{false, true}) for (boolean first : new boolean[]{false, true}) for (boolean cs : new boolean[]{false, true}) for (boolean inFirst : new boolean[]{true, false}) {
            String head = "component " + (rx ? "regex " : "") + "replace " + (first ? "first " : "");
            String tail = cs ? " with case sensitivity" : "";
            String pat = head + (inFirst ? "%strings% in %~textcomps% with %object%" : "%strings% with %object% in %~textcomps%") + tail;
            final boolean frx = rx, ffirst = first, fcs = cs, fin = inFirst;
            Syntax.effect(pat, (c, a) -> {
                Expr target = fin ? a[1] : a[2]; Expr with = fin ? a[2] : a[1];
                String rep = Types.str(with.one(c)); List<Object> out = new ArrayList<>();
                for (Object t : target.all(c)) {
                    String h = Types.str(t);
                    for (Object needle : a[0].all(c)) {
                        int flags = fcs ? 0 : Pattern.CASE_INSENSITIVE;
                        Matcher m = Pattern.compile(frx ? Types.str(needle) : Pattern.quote(Types.str(needle)), flags).matcher(h);
                        String r = frx ? rep : Matcher.quoteReplacement(rep);
                        try { h = ffirst ? m.replaceFirst(r) : m.replaceAll(r); } catch (RuntimeException e) { throw new SkriptException("Invalid replacement: " + e.getMessage()); }
                    }
                    out.add(h);
                }
                target.change(c, Expr.Mode.SET, out);
            });
        }

        // ---- sleep thread (capped so a script can't hang the server for long)
        Syntax.effect("(sleep|halt) thread for %timespan%", (c, a) -> {
            long ms = Math.max(0, Math.min(10_000, (long) (Types.toNum(a[0].one(c)) * 50)));
            try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
    }

    private static WeightedList weighted(Expr e, Ctx c) {
        if (e.one(c) instanceof WeightedList w) return w;
        throw new SkriptException("Expected a weighted list (use 'a new weightedlist')");
    }
}
