package dev.skfabric.engine;

import java.util.*;
import java.util.regex.*;

/**
 * Skript text-colour, containment, regex-replace and vector-rotation expressions. Pure engine code, covered by
 * SkriptTextVectorParityTest. Colour codes use '&' (or the section sign) like the rest of SkFabric's text handling.
 */
public final class SkriptTextVectorParity {
    private SkriptTextVectorParity() {}

    private static final Pattern CODE = Pattern.compile("[&\u00a7]([0-9a-fk-orA-FK-OR])|[&\u00a7]#([0-9a-fA-F]{6})");
    private static final String[] NAMES = {"black", "dark blue", "dark green", "dark aqua", "dark red", "dark purple", "gold", "gray",
            "dark gray", "blue", "green", "aqua", "red", "light purple", "yellow", "white"};

    static String colorize(String s) { return Pattern.compile("&([0-9a-fk-orA-FK-OR])").matcher(s).replaceAll("\u00a7$1"); }
    static String uncolor(String s) { return CODE.matcher(s).replaceAll(""); }
    static String raw(String s) { return s.replace('\u00a7', '&'); }

    /** Colour codes ("a", "c", "#ff0000") or colour names of the colour codes in s, in order of appearance. */
    static List<Object> colors(String s, boolean codes) {
        List<Object> out = new ArrayList<>(); Matcher m = CODE.matcher(s);
        while (m.find()) {
            if (m.group(2) != null) { out.add(codes ? "#" + m.group(2).toLowerCase(Locale.ROOT) : "#" + m.group(2).toLowerCase(Locale.ROOT)); continue; }
            char c = Character.toLowerCase(m.group(1).charAt(0)); int i = Character.digit(c, 16);
            if (c >= 'k' && c <= 'o' || c == 'r') continue; // formatting codes are not colours
            if (i >= 0) out.add(codes ? String.valueOf(c) : NAMES[i]);
        }
        return out;
    }

    static Types.Vector rotateAround(Types.Vector v, Types.Vector axis, double degrees) {
        Types.Vector k = axis.normalize(); double t = Math.toRadians(degrees), cos = Math.cos(t), sin = Math.sin(t);
        return v.scale(cos).add(k.cross(v).scale(sin)).add(k.scale(k.dot(v) * (1 - cos)));
    }

    private static String s(Expr e, Ctx c) { return Types.str(e.one(c)); }

    public static void register() {
        Syntax.expr("(colored|coloured|colo[u]r-)%strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) o.add(colorize(Types.str(v))); return o; }));
        Syntax.expr("(uncolored|uncoloured|non-colored|non-coloured|un-colored|un-coloured|uncolo[u]r-|non-colo[u]r-)%strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) o.add(uncolor(Types.str(v))); return o; }));
        Syntax.expr("raw %strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) o.add(raw(Types.str(v))); return o; }));
        Syntax.expr("[all [[of] the]|the] string colo[u]r[s] [codes] of %strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) o.addAll(colors(Types.str(v), false)); return o; }));
        Syntax.expr("[all [[of] the]|the] string colo[u]r code[s] of %strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) o.addAll(colors(Types.str(v), true)); return o; }));
        Syntax.expr("[the] first string colo[u]r[s] [codes] of %strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) { var l = colors(Types.str(v), false); if (!l.isEmpty()) o.add(l.get(0)); } return o; }));
        Syntax.expr("[the] first string colo[u]r code[s] of %strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) { var l = colors(Types.str(v), true); if (!l.isEmpty()) o.add(l.get(0)); } return o; }));
        Syntax.expr("[the] last string colo[u]r[s] [codes] of %strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) { var l = colors(Types.str(v), false); if (!l.isEmpty()) o.add(l.get(l.size() - 1)); } return o; }));
        Syntax.expr("[the] last string colo[u]r code[s] of %strings%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); for (Object v : a[0].all(c)) { var l = colors(Types.str(v), true); if (!l.isEmpty()) o.add(l.get(l.size() - 1)); } return o; }));

        Syntax.expr("contents of %objects% contain %objects%", a -> Expr.fn(c -> { List<Object> have = a[0].all(c); for (Object w : a[1].all(c)) if (!have.contains(w) && !have.stream().anyMatch(h -> Types.str(h).equals(Types.str(w)))) return false; return true; }));
        Syntax.expr("contents of %objects% (do not|don't) contain %objects%", a -> Expr.fn(c -> { List<Object> have = a[0].all(c); for (Object w : a[1].all(c)) if (have.contains(w) || have.stream().anyMatch(h -> Types.str(h).equals(Types.str(w)))) return false; return true; }));

        Syntax.expr("%strings% where first instance of %string% (is|are) replaced with %string%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); String f = s(a[1], c), r = s(a[2], c);
            for (Object v : a[0].all(c)) { String x = Types.str(v); int i = f.isEmpty() ? -1 : x.indexOf(f); o.add(i < 0 ? x : x.substring(0, i) + r + x.substring(i + f.length())); } return o; }));
        Syntax.expr("%strings% where [all instances of] regex [pattern] %string% (is|are) replaced with %string%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); Pattern p = Pattern.compile(s(a[1], c)); String r = s(a[2], c);
            for (Object v : a[0].all(c)) o.add(p.matcher(Types.str(v)).replaceAll(r)); return o; }));
        Syntax.expr("%strings% where first instance of regex [pattern] %string% (is|are) replaced with %string%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); Pattern p = Pattern.compile(s(a[1], c)); String r = s(a[2], c);
            for (Object v : a[0].all(c)) o.add(p.matcher(Types.str(v)).replaceFirst(r)); return o; }));

        Syntax.expr("%vectors% rotated around [the] %vector% by %number%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); Types.Vector ax = (Types.Vector) a[1].one(c); double d = Types.toNum(a[2].one(c));
            for (Object v : a[0].all(c)) o.add(rotateAround((Types.Vector) v, ax, d)); return o; }));
        for (String axis : new String[]{"x", "y", "z"}) {
            Types.Vector ax = new Types.Vector(axis.equals("x") ? 1 : 0, axis.equals("y") ? 1 : 0, axis.equals("z") ? 1 : 0);
            Syntax.expr("%vectors% rotated around [the] [global] " + axis + "(-| )axis by %number%", a -> Expr.fn(c -> { List<Object> o = new ArrayList<>(); double d = Types.toNum(a[1].one(c));
                for (Object v : a[0].all(c)) o.add(rotateAround((Types.Vector) v, ax, d)); return o; }));
            Props.def(axis + " component|" + axis + " components|vector " + axis + " component|vector " + axis + " components|vector " + axis, o -> o instanceof Types.Vector v ? (Object) (axis.equals("x") ? v.x() : axis.equals("y") ? v.y() : v.z()) : null, null);
        }
    }
}
