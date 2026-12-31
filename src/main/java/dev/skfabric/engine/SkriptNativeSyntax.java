package dev.skfabric.engine;

import java.time.*;
import java.util.*;
import java.util.function.Predicate;

/**
 * Native Skript syntax that was still missing from the engine layer: random numbers, type names, rounding variants,
 * substrings, ordinal elements, list utilities, trigonometry, timespan conversion and a few conditions/effects.
 * Pure engine code; no Minecraft classes.
 */
public final class SkriptNativeSyntax {
    private SkriptNativeSyntax() {}

    private static double n(Expr e, Ctx c) { return Types.toNum(e.one(c)); }
    private static String s(Expr e, Ctx c) { return Types.str(e.one(c)); }
    private static List<Object> map(Expr e, Ctx c, java.util.function.Function<Object, Object> f) {
        List<Object> out = new ArrayList<>(); for (Object v : e.all(c)) out.add(f.apply(v)); return out;
    }

    static String typeName(Object o) {
        if (o == null) return "none";
        if (o instanceof Number) return "number";
        if (o instanceof String) return "text";
        if (o instanceof Boolean) return "boolean";
        if (o instanceof Types.Timespan) return "timespan";
        if (o instanceof Types.Date) return "date";
        if (o instanceof List) return "list";
        String simple = o.getClass().getSimpleName();
        return simple.isEmpty() ? "object" : simple.toLowerCase(Locale.ROOT);
    }

    private static long unitTicks(String unit) {
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "tick", "ticks" -> 1;
            case "second", "seconds" -> 20;
            case "minute", "minutes" -> 1200;
            case "hour", "hours" -> 72000;
            case "day", "days" -> 1728000;
            case "week", "weeks" -> 12096000;
            case "month", "months" -> 2592000;
            case "year", "years" -> 31536000;
            default -> 0;
        };
    }

    private static void typeCheck(String plural, Predicate<Object> test) {
        Syntax.cond("%objects% (is|are) " + plural, (c, a) -> {
            List<Object> l = a[0].all(c);
            if (l.isEmpty()) return false;
            for (Object o : l) if (!test.test(o)) return false;
            return true;
        });
    }

    static List<Object> callNamed(String name, Expr args, Ctx c) {
        List<List<Object>> av = new ArrayList<>();
        if (args != null) for (Object o : args.all(c)) av.add(Types.list(o));
        Func f = Bus.FUNCS.get(name.toLowerCase(Locale.ROOT));
        List<Object> r = f != null ? f.call(av) : JavaFunctions.call(name, av);
        if (r == null && f == null) r = Builtins.call(name, av);
        if (r == null && f == null && !JavaFunctions.exists(name) && !Builtins.exists(name)) throw new SkriptException("Unknown function '" + name + "'");
        return r;
    }

    /** `shoot X from Y:` / `make Y shoot X:` with an indented body: runs the shoot effect, then the body with event-entity set. */
    static boolean section(Parser p, Parser.Node n, String body, List<Block.Stmt> out) {
        if (n.kids().isEmpty()) return false;
        if (!body.matches("(?i)^(shoot\\s+.+|(make|let)\\s+.+\\s+shoot\\s+.+)$")) return false;
        Block shoot = p.block(List.of(new Parser.Node(n.line(), body, List.of())));
        Block inner = p.block(n.kids());
        out.add((c, next) -> shoot.run(c, () -> inner.run(c, next)));
        return true;
    }

    public static void register() {
        // ---- random numbers
        Syntax.expr("[a[n]] random (number|decimal) (between|from) %number% (and|to) %number%", a -> Expr.fn(c -> {
            double x = n(a[0], c), y = n(a[1], c); double lo = Math.min(x, y), hi = Math.max(x, y);
            return lo + new Random().nextDouble() * (hi - lo);
        }));
        Syntax.expr("[a[n]] random integer (between|from) %number% (and|to) %number%", a -> Expr.fn(c -> {
            long x = (long) Math.floor(n(a[0], c)), y = (long) Math.floor(n(a[1], c)); long lo = Math.min(x, y), hi = Math.max(x, y);
            return (double) (lo + (long) (new Random().nextDouble() * (hi - lo + 1)));
        }));

        // spelled out: patterns that start with an optional word are not tried before the "and" list splitting
        Syntax.expr("(a|an) random number between %number% and %number%", a -> Expr.fn(c -> {
            double x = n(a[0], c), y = n(a[1], c); return Math.min(x, y) + new Random().nextDouble() * Math.abs(y - x);
        }));
        Syntax.expr("(a|an) random decimal between %number% and %number%", a -> Expr.fn(c -> {
            double x = n(a[0], c), y = n(a[1], c); return Math.min(x, y) + new Random().nextDouble() * Math.abs(y - x);
        }));
        Syntax.expr("(a|an) random integer between %number% and %number%", a -> Expr.fn(c -> {
            long x = (long) Math.floor(n(a[0], c)), y = (long) Math.floor(n(a[1], c)); long lo = Math.min(x, y), hi = Math.max(x, y);
            return (double) (lo + (long) (new Random().nextDouble() * (hi - lo + 1)));
        }));

        // ---- type names
        Syntax.expr("(type|class) of %object%", a -> Expr.fn(c -> {
            Object o = a[0].one(c);
            Props.Def d = Props.find("type");
            if (d != null && o != null) { Object v = d.get().apply(o); if (v != null) return v; }
            return typeName(o);
        }));

        // ---- rounding (down/up first so the bare forms don't swallow the direction word)
        Syntax.expr("rounded down %numbers%", a -> c -> map(a[0], c, o -> Math.floor(Types.toNum(o))));
        Syntax.expr("%numbers% rounded down", a -> c -> map(a[0], c, o -> Math.floor(Types.toNum(o))));
        Syntax.expr("rounded up %numbers%", a -> c -> map(a[0], c, o -> Math.ceil(Types.toNum(o))));
        Syntax.expr("%numbers% rounded up", a -> c -> map(a[0], c, o -> Math.ceil(Types.toNum(o))));
        Syntax.expr("rounded %numbers%", a -> c -> map(a[0], c, o -> (double) Math.round(Types.toNum(o))));
        Syntax.expr("%numbers% rounded", a -> c -> map(a[0], c, o -> (double) Math.round(Types.toNum(o))));

        // ---- text
        Syntax.expr("(trim|trimmed) %strings%", a -> c -> map(a[0], c, o -> Types.str(o).strip()));
        Syntax.expr("%strings% trimmed", a -> c -> map(a[0], c, o -> Types.str(o).strip()));
        Syntax.expr("[the] (subtext|substring|part) of %string% (from|between) [(character|char|index)[es|s]] %number% (to|and) %number%", a -> Expr.fn(c -> {
            String t = s(a[0], c); int from = (int) n(a[1], c), to = (int) n(a[2], c);
            if (from > to) { int x = from; from = to; to = x; }
            from = Math.max(1, from); to = Math.min(t.length(), to);
            return from > to ? "" : t.substring(from - 1, to);
        }));
        Syntax.expr("(unicode|character code|code point) of %string%", a -> Expr.fn(c -> { String t = s(a[0], c); return t.isEmpty() ? null : (Object) (double) t.codePointAt(0); }));
        Syntax.expr("character (from|with) (code|unicode) %number%", a -> Expr.fn(c -> new String(Character.toChars((int) n(a[0], c)))));
        Syntax.expr("(number|amount) of (characters|chars) in %string%", a -> Expr.fn(c -> (double) s(a[0], c).length()));

        // ---- lists
        Syntax.expr("[the] %number%(st|nd|rd|th) element [out] of %objects%", a -> Expr.fn(c -> {
            List<Object> l = a[1].all(c); int i = (int) n(a[0], c); return i >= 1 && i <= l.size() ? l.get(i - 1) : null;
        }));
        Syntax.expr("%number% random elements out of %objects%", a -> c -> {
            List<Object> l = new ArrayList<>(a[1].all(c)); Collections.shuffle(l); int k = (int) Math.max(0, n(a[0], c));
            return new ArrayList<>(l.subList(0, Math.min(k, l.size())));
        });
        Syntax.expr("(unique|distinct) %objects%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (out.stream().noneMatch(x -> Types.equal(x, o))) out.add(o);
            return out;
        });
        Syntax.effect("sort %objects% in (descending|reverse) order", (c, a) -> {
            if (!a[0].changeable()) throw new SkriptException("Can only sort a variable or property");
            List<Object> l = new ArrayList<>(a[0].all(c));
            l.sort((x, y) -> { Integer k = Types.compare(y, x); return k != null ? k : Types.str(y).compareToIgnoreCase(Types.str(x)); });
            a[0].change(c, Expr.Mode.SET, l);
        });
        Syntax.effect("sort %objects% in ascending order", (c, a) -> {
            if (!a[0].changeable()) throw new SkriptException("Can only sort a variable or property");
            List<Object> l = new ArrayList<>(a[0].all(c));
            l.sort((x, y) -> { Integer k = Types.compare(x, y); return k != null ? k : Types.str(x).compareToIgnoreCase(Types.str(y)); });
            a[0].change(c, Expr.Mode.SET, l);
        });
        Syntax.effect("shuffle %objects%", (c, a) -> {
            if (!a[0].changeable()) throw new SkriptException("Can only shuffle a variable or property");
            List<Object> l = new ArrayList<>(a[0].all(c)); Collections.shuffle(l); a[0].change(c, Expr.Mode.SET, l);
        });
        Syntax.effect("reverse %objects%", (c, a) -> {
            if (!a[0].changeable()) throw new SkriptException("Can only reverse a variable or property");
            List<Object> l = new ArrayList<>(a[0].all(c)); Collections.reverse(l); a[0].change(c, Expr.Mode.SET, l);
        });
        Syntax.effect("swap %objects% and %objects%", (c, a) -> {
            if (!a[0].changeable() || !a[1].changeable()) throw new SkriptException("Both values must be changeable variables or properties");
            List<Object> left = new ArrayList<>(a[0].all(c)), right = new ArrayList<>(a[1].all(c));
            a[0].change(c, Expr.Mode.SET, right); a[1].change(c, Expr.Mode.SET, left);
        });

        // ---- math constants and functions (trig in degrees, like Skript)
        Syntax.expr("e", a -> Expr.fn(c -> Math.E));
        Syntax.expr("[positive] infinity", a -> Expr.fn(c -> Double.POSITIVE_INFINITY));
        Syntax.expr("negative infinity", a -> Expr.fn(c -> Double.NEGATIVE_INFINITY));
        Syntax.expr("sin[e] of %number%", a -> Expr.fn(c -> Math.sin(Math.toRadians(n(a[0], c)))));
        Syntax.expr("cos[ine] of %number%", a -> Expr.fn(c -> Math.cos(Math.toRadians(n(a[0], c)))));
        Syntax.expr("tan[gent] of %number%", a -> Expr.fn(c -> Math.tan(Math.toRadians(n(a[0], c)))));
        Syntax.expr("(asin|arcsin|arc sine) of %number%", a -> Expr.fn(c -> Math.toDegrees(Math.asin(n(a[0], c)))));
        Syntax.expr("(acos|arccos|arc cosine) of %number%", a -> Expr.fn(c -> Math.toDegrees(Math.acos(n(a[0], c)))));
        Syntax.expr("(atan|arctan|arc tangent) of %number%", a -> Expr.fn(c -> Math.toDegrees(Math.atan(n(a[0], c)))));
        Syntax.expr("(ln|natural log[arithm]) of %number%", a -> Expr.fn(c -> Math.log(n(a[0], c))));
        Syntax.expr("log[arithm] of %number%", a -> Expr.fn(c -> Math.log10(n(a[0], c))));
        Syntax.expr("log[arithm] base %number% of %number%", a -> Expr.fn(c -> Math.log(n(a[1], c)) / Math.log(n(a[0], c))));

        // ---- time
        final String unit = "(tick|second|minute|hour|day|week|month|year)";
        for (String u : new String[]{"ticks", "seconds", "minutes", "hours", "days", "weeks"}) {
            long per = unitTicks(u);
            Syntax.expr("%timespan% in " + u, a -> Expr.fn(c -> spanTicks(a[0].one(c)) / (double) per));
        }
        Syntax.exprDetailed("[the] " + unit + "[s] of %timespans%", (a, source) -> {
            long per = unitTicks(unitBeforeOf(source));
            return Expr.fn(c -> spanTicks(a[0].one(c)) / (double) per);
        });
        Syntax.exprDetailed("%timespans%'[s] " + unit + "[s]", (a, source) -> {
            long per = unitTicks(unitAfterPossessive(source));
            return Expr.fn(c -> spanTicks(a[0].one(c)) / (double) per);
        });
        Syntax.expr("[the] time until %date%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d ? new Types.Timespan(Math.max(0, (d.millis() - System.currentTimeMillis()) / 50)) : null));
        Syntax.expr("today", a -> Expr.fn(c -> new Types.Date(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())));
        Syntax.expr("yesterday", a -> Expr.fn(c -> new Types.Date(LocalDate.now().minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())));
        Syntax.expr("tomorrow", a -> Expr.fn(c -> new Types.Date(LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())));


        // ---- running functions by name, and raising script errors
        Syntax.effect("(run|execute) function %string% [with arg[ument][s] %-objects%]", (c, a) -> callNamed(s(a[0], c), a[1], c));
        Syntax.expr("[the] result[s] of (running|executing) function %string% [with arg[ument][s] %-objects%]", a -> c -> {
            List<Object> r = callNamed(s(a[0], c), a[1], c); return r == null ? new ArrayList<>() : r;
        });
        Syntax.effect("throw [a[n]] [runtime] error [with [message]] %string%", (c, a) -> { throw new SkriptException(s(a[0], c)); });
        Syntax.effect("throw %string%", (c, a) -> { throw new SkriptException(s(a[0], c)); });

        // ---- conditions
        // The numeric range condition must be registered before the entity location-box condition: both have the
        // same specificity, and a bare number also parses as an `%entity%` slot, so the entity pattern would
        // otherwise capture `5 is within 1 and 10` and return false.
        Syntax.cond("%number% is within %number% and %number%", (c, a) -> { double v = n(a[0], c), x = n(a[1], c), y = n(a[2], c); return v >= Math.min(x, y) && v <= Math.max(x, y); });
        Syntax.cond("%entity% is within %location% and %location%", (c, a) -> PumpkinValueExpressions.isWithin(a[0].one(c), a[1].one(c), a[2].one(c)));
        Syntax.cond("%objects% equals %objects%", (c, a) -> {
            List<Object> l = a[0].all(c), r = a[1].all(c);
            if (l.size() != r.size()) return false;
            for (int i = 0; i < l.size(); i++) if (!Types.equal(l.get(i), r.get(i))) return false;
            return true;
        });
        typeCheck("(numbers|decimals)", o -> o instanceof Number);
        typeCheck("integers", o -> o instanceof Number x && x.doubleValue() == Math.rint(x.doubleValue()));
        typeCheck("(texts|strings)", o -> o instanceof String);
        typeCheck("booleans", o -> o instanceof Boolean);
        typeCheck("timespans", o -> o instanceof Types.Timespan);
        typeCheck("dates", o -> o instanceof Types.Date);
    }

    private static long spanTicks(Object o) { if (o instanceof Types.Timespan t) return t.ticks(); if (o == null) return 0; try { return (long) (Types.toNum(o) * 20); } catch (RuntimeException e) { return 0; } }

    /** Unit word right before ` of ` in `ticks of 2 seconds`. */
    private static String unitBeforeOf(String source) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)\\b(tick|second|minute|hour|day|week|month|year)s?\\s+of\\b").matcher(source);
        return m.find() ? m.group(1) : "tick";
    }

    /** Unit word after the possessive in `2 seconds' ticks`. */
    private static String unitAfterPossessive(String source) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)'s?\\s+(tick|second|minute|hour|day|week|month|year)s?\\s*$").matcher(source);
        return m.find() ? m.group(1) : "tick";
    }
}
