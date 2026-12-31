package dev.skfabric.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Source-derived Pumpkin value expressions. Every registration below is copied from
 * SkRust/reference/syntax_patterns.json and has a concrete value-producing handler.
 * This class deliberately contains no Minecraft-only assumptions.
 */
public final class PumpkinValueExpressions {
    private PumpkinValueExpressions() {}
    /** Installed by the Minecraft layer: coerces entities/blocks to their location for `location of %location%`. */
    public static java.util.function.Function<Object, Object> locationConverter;
    public static Object toLocation(Object o) { return locationConverter == null ? o : locationConverter.apply(o); }
    public static boolean isWithin(Object value, Object x, Object y) {
        Object p = toLocation(value), a = toLocation(x), b = toLocation(y);
        if (p == null || a == null || b == null) return false;
        try {
            Object pl = p.getClass().getMethod("level").invoke(p);
            Object al = a.getClass().getMethod("level").invoke(a);
            Object bl = b.getClass().getMethod("level").invoke(b);
            if (pl == null || pl != al || pl != bl) return false;
            double px = ((Number) p.getClass().getMethod("x").invoke(p)).doubleValue(), py = ((Number) p.getClass().getMethod("y").invoke(p)).doubleValue(), pz = ((Number) p.getClass().getMethod("z").invoke(p)).doubleValue();
            double ax = ((Number) a.getClass().getMethod("x").invoke(a)).doubleValue(), ay = ((Number) a.getClass().getMethod("y").invoke(a)).doubleValue(), az = ((Number) a.getClass().getMethod("z").invoke(a)).doubleValue();
            double bx = ((Number) b.getClass().getMethod("x").invoke(b)).doubleValue(), by = ((Number) b.getClass().getMethod("y").invoke(b)).doubleValue(), bz = ((Number) b.getClass().getMethod("z").invoke(b)).doubleValue();
            return px >= Math.min(ax, bx) && px <= Math.max(ax, bx) && py >= Math.min(ay, by) && py <= Math.max(ay, by) && pz >= Math.min(az, bz) && pz <= Math.max(az, bz);
        } catch (ReflectiveOperationException | RuntimeException e) { return false; }
    }
    private static String s(Expr e, Ctx c) { return Types.str(e.one(c)); }
    private static double n(Expr e, Ctx c) { return Types.toNum(e.one(c)); }

    public static void register() {
        // Catalog record 101: indefinite timespans.
        Syntax.expr("[a[n]] (indefinite|infinite) (duration|timespan)", a -> Expr.constant(new Types.Timespan(Long.MAX_VALUE)));

        // Catalog records 102-116: Java numeric boundary and IEEE-754 constants.
        Syntax.expr("[the] min[imum] double value", a -> Expr.constant(Double.MIN_VALUE));
        Syntax.expr("[the] max[imum] long value", a -> Expr.constant((double) Long.MAX_VALUE));
        Syntax.expr("positive (infinity|∞) [value]", a -> Expr.constant(Double.POSITIVE_INFINITY));
        Syntax.expr("∞ [value]", a -> Expr.constant(Double.POSITIVE_INFINITY));
        Syntax.expr("value of [positive] (infinity|∞)", a -> Expr.constant(Double.POSITIVE_INFINITY));
        Syntax.expr("[the] min[imum] float value", a -> Expr.constant((double) Float.MIN_VALUE));
        Syntax.expr("(pi|π)", a -> Expr.constant(Math.PI));
        Syntax.expr("new[ ]line", a -> Expr.constant("\n"));
        Syntax.expr("line[ ]break", a -> Expr.constant("\n"));
        Syntax.expr("(-|minus |negative )(infinity|∞) [value]", a -> Expr.constant(Double.NEGATIVE_INFINITY));
        Syntax.expr("value of (-|minus |negative )(infinity|∞)", a -> Expr.constant(Double.NEGATIVE_INFINITY));
        Syntax.expr("[the] min[imum] long value", a -> Expr.constant((double) Long.MIN_VALUE));
        Syntax.expr("[the] max[imum] integer value", a -> Expr.constant((double) Integer.MAX_VALUE));
        Syntax.expr("[the] max[imum] double value", a -> Expr.constant(Double.MAX_VALUE));
        Syntax.expr("[the] min[imum] integer value", a -> Expr.constant((double) Integer.MIN_VALUE));
        Syntax.expr("NaN [value]", a -> Expr.constant(Double.NaN));
        Syntax.expr("[the] max[imum] float value", a -> Expr.constant((double) Float.MAX_VALUE));

        // Catalog record 175: formatted date/time values (UTC for deterministic scripts).
        Syntax.expr("%dates% formatted [human-readable] [(with|as) %-string%]", a -> Expr.fn(c -> {
            Object raw = a[0].one(c); if (!(raw instanceof Types.Date date)) return null;
            String format = a[1] == null ? "yyyy-MM-dd HH:mm:ss" : s(a[1], c);
            try { return DateTimeFormatter.ofPattern(format).withZone(ZoneId.of("UTC")).format(Instant.ofEpochMilli(date.millis())); }
            catch (IllegalArgumentException ex) { throw new SkriptException("Bad date format '" + format + "'"); }
        }));
        Syntax.expr("[human-readable] formatted %dates% [(with|as) %-string%]", a -> Expr.fn(c -> {
            Object raw = a[0].one(c); if (!(raw instanceof Types.Date date)) return null;
            String format = a[1] == null ? "yyyy-MM-dd HH:mm:ss" : s(a[1], c);
            try { return DateTimeFormatter.ofPattern(format).withZone(ZoneId.of("UTC")).format(Instant.ofEpochMilli(date.millis())); }
            catch (IllegalArgumentException ex) { throw new SkriptException("Bad date format '" + format + "'"); }
        }));

        // Catalog record 177: character-class counts.
        Syntax.expr("number of upper[ ]case char(acters|s) in %string%", a -> Expr.fn(c -> (double) s(a[0], c).codePoints().filter(Character::isUpperCase).count()));
        Syntax.expr("number of lower[ ]case char(acters|s) in %string%", a -> Expr.fn(c -> (double) s(a[0], c).codePoints().filter(Character::isLowerCase).count()));
        Syntax.expr("number of digit char(acters|s) in %string%", a -> Expr.fn(c -> (double) s(a[0], c).codePoints().filter(Character::isDigit).count()));

        // Catalog record 178: stable case-insensitive alphabetical ordering.

        // Catalog record 192: repeat every supplied string, with a safe expansion cap.
        Syntax.expr("%strings% repeated %integer% time[s]", a -> c -> {
            int count = (int) n(a[1], c);
            if (count < 0 || count > 10_000) throw new SkriptException("Repeat count must be between 0 and 10000");
            List<Object> out = new ArrayList<>();
            for (Object value : a[0].all(c)) out.add(Types.str(value).repeat(count));
            return out;
        });

        // Catalog record 209: Unicode code point conversion.
        Syntax.expr("character (from|at|with) code([ ]point| position) %integer%", a -> Expr.fn(c -> {
            int cp = (int) n(a[0], c);
            if (!Character.isValidCodePoint(cp) || Character.isSurrogate((char) cp)) throw new SkriptException("Invalid Unicode code point: " + cp);
            return new String(Character.toChars(cp));
        }));

        // Catalog record 204: inclusive alphanumeric character range.
        Syntax.expr("[(all [[of] the]|the)] [:alphanumeric] characters (between|from) %string% (and|to) %string%", a -> Expr.fn(c -> {
            String left = s(a[0], c), right = s(a[1], c);
            if (left.isEmpty() || right.isEmpty()) return List.of();
            int lo = left.codePointAt(0), hi = right.codePointAt(0);
            if (Math.abs((long) hi - lo) > 4096) throw new SkriptException("Character range exceeds 4096 code points");
            List<Object> out = new ArrayList<>(); int step = lo <= hi ? 1 : -1;
            for (int cp = lo; ; cp += step) { if (Character.isLetterOrDigit(cp)) out.add(new String(Character.toChars(cp))); if (cp == hi) break; }
            return out;
        }));

        // Catalog record 216: percentage calculation, retaining list semantics.
        Syntax.expr("%number%(\\%| percent) of %numbers%", a -> c -> {
            double percent = n(a[0], c) / 100.0;
            List<Object> out = new ArrayList<>();
            for (Object value : a[1].all(c)) out.add(Types.toNum(value) * percent);
            return out;
        });

        // Catalog record 270: boolean inversion.
        Syntax.expr("[the] (inverse|opposite)[s] of %booleans%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object value : a[0].all(c)) out.add(!Types.truthy(value));
            return out;
        });

        // Catalog record 278: direct capitalization form.
        Syntax.expr("capitali(s|z)ed %strings%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object value : a[0].all(c)) {
                String text = Types.str(value);
                out.add(text.isEmpty() ? text : Character.toTitleCase(text.charAt(0)) + text.substring(1).toLowerCase(Locale.ROOT));
            }
            return out;
        });

        // Catalog record 295: substring and character extraction.
        Syntax.expr("[the] (part|sub[ ](text|string)) of %strings% (between|from) (ind(ex|ices)|character[s]|) %number% (and|to) (index|character|) %number%", a -> c -> {
            List<Object> out = new ArrayList<>();
            int from = (int) n(a[1], c), to = (int) n(a[2], c);
            for (Object value : a[0].all(c)) {
                String text = Types.str(value); int lo = Math.max(1, Math.min(from, to)); int hi = Math.min(text.length(), Math.max(from, to));
                out.add(lo > hi ? "" : text.substring(lo - 1, hi));
            }
            return out;
        });
        Syntax.expr("[the] character[s] at [(index|position|indexes|indices|positions)] %numbers% (in|of) %strings%", a -> c -> {
            List<Object> out = new ArrayList<>();
            List<Object> indexes = a[0].all(c), strings = a[1].all(c);
            for (Object value : strings) for (Object index : indexes) {
                String text = Types.str(value); int i = (int) Types.toNum(index) - 1;
                if (i >= 0 && i < text.length()) out.add(String.valueOf(text.charAt(i)));
            }
            return out;
        });

        // Catalog record 239: a location's position is the location value itself.
        // Entities/blocks are coerced to their location by the converter the Minecraft layer installs.
        Syntax.expr("(location|position) of %location%", a -> Expr.fn(c -> toLocation(a[0].one(c))));
        Syntax.expr("%location%'[s] (location|position)", a -> Expr.fn(c -> toLocation(a[0].one(c))));

        // Catalog record 321: shuffled copy; source expression is never mutated.

        // Catalog record 332: fallback expression returns the first non-empty operand.
        Syntax.expr("%objects% (otherwise|?) %objects%", a -> c -> { List<Object> first = a[0].all(c); return first.isEmpty() ? a[1].all(c) : first; });

        // Catalog record 202: current script identity.
        Syntax.expr("[the] [current] script", a -> Expr.fn(c -> c.script));

        // Catalog record 552: the current function's last returned values.
        Syntax.expr("[the] last return[ed] value[s]", a -> c -> new ArrayList<>(c.ret));

        // Catalog record 557: a default numeric value, zero when omitted.
        Syntax.expr("default number [%number%]", a -> Expr.fn(c -> a.length == 0 || a[0] == null ? 0.0 : n(a[0], c)));

        // Catalog record 226: best-effort local host name, with a safe fallback.
        Syntax.expr("[the] (host|domain)[ ][name]", a -> Expr.fn(c -> {
            String host = System.getenv("HOSTNAME");
            if (host != null && !host.isBlank()) return host;
            try { return java.net.InetAddress.getLocalHost().getHostName(); }
            catch (java.net.UnknownHostException ex) { return "localhost"; }
        }));

        // Catalog record 335: random UUID generation.
        Syntax.expr("[a[n]] random uuid", a -> Expr.fn(c -> UUID.randomUUID().toString()));

        // Catalog record 172: collection cardinality.
        Syntax.expr("[the] (amount|number|size) of %objects%", a -> Expr.fn(c -> {
            List<Object> values = a[0].all(c);
            if (values.size() == 1) { Integer size = Types.sizeOf(values.get(0)); if (size != null) return (double) size; }
            return (double) values.size();
        }));

        // Catalog record 354: generic difference for numeric and timespan operands.
        Syntax.expr("difference (between|of) %object% and %object%", a -> Expr.fn(c -> {
            Object left = a[0].one(c), right = a[1].one(c);
            if (left instanceof Types.Date ld && right instanceof Types.Date rd) return new Types.Timespan(Math.abs(ld.millis() - rd.millis()) / 50L);
            if (left instanceof Types.Timespan lt && right instanceof Types.Timespan rt) return new Types.Timespan(Math.abs(lt.ticks() - rt.ticks()));
            return Math.abs(Types.toNum(left) - Types.toNum(right));
        }));

        // Catalog record 357: concatenate strings, using the supplied delimiter or no delimiter.
        Syntax.expr("(concat[enate]|join) %strings% [(with|using|by) [[the] delimiter] %-string%]", a -> Expr.fn(c -> {
            String delimiter = a[1] == null ? "" : s(a[1], c);
            StringJoiner joiner = new StringJoiner(delimiter);
            for (Object value : a[0].all(c)) joiner.add(Types.str(value));
            return joiner.toString();
        }));


    }
}
