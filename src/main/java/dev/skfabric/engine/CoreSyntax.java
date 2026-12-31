package dev.skfabric.engine;

import java.util.*;
import java.math.BigInteger;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.*;

/** Syntax that needs no Minecraft classes. Order: registerBasics() -> Minecraft syntax -> registerFallbacks(). */
public final class CoreSyntax {
    private CoreSyntax() {}

    static double n(Expr e, Ctx c) { return Types.toNum(e.one(c)); }
    static String s(Expr e, Ctx c) { return Types.str(e.one(c)); }

    public static void registerBasics() {
        // ---- literal resolvers (used for command args and typed literals) ----
        Types.resolver("number|integer|long|double|float", t -> { try { return Double.parseDouble(t.trim()); } catch (NumberFormatException e) { return null; } });
        Types.resolver("boolean", t -> t.equalsIgnoreCase("true") || t.equalsIgnoreCase("yes") ? Boolean.TRUE : t.equalsIgnoreCase("false") || t.equalsIgnoreCase("no") ? Boolean.FALSE : null);
        Types.resolver("timespan", Types::timespan);

        // Pumpkin expressions are registered before broad fallback patterns such as
        // "number of %objects%" so their specific source syntax wins dispatch.
        PumpkinValueExpressions.register();
        PumpkinBatch13.register();
        PumpkinBatch16.register();
        BoundSyntax.register();
        PumpkinBatch17.register();
        PumpkinBatch20.register();
        SkBeeRemainingEngine.register();
        Batch3Engine.register();
        PumpkinBatch12.register();
        PumpkinBatch11.register();   // list-or-text position/index expressions must precede the text-only Batch 9 variants
        PumpkinBatch9Expressions.register();
        PumpkinBatch10.register();

        // ---- dates ----
        Syntax.expr("now", a -> Expr.fn(c -> new Types.Date(System.currentTimeMillis())));
        Syntax.expr("unix timestamp", a -> Expr.fn(c -> (double) (System.currentTimeMillis() / 1000)));
        Syntax.expr("unix timestamp of %object%", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Date d ? (Object) (double) (d.millis() / 1000) : null));
        Syntax.expr("date from unix timestamp %number%", a -> Expr.fn(c -> new Types.Date((long) (n(a[0], c) * 1000))));
        Syntax.expr("%object% formatted as %string%", a -> Expr.fn(c -> {
            if (!(a[0].one(c) instanceof Types.Date d)) return null;
            try { return java.time.format.DateTimeFormatter.ofPattern(s(a[1], c)).withZone(java.time.ZoneOffset.UTC).format(java.time.Instant.ofEpochMilli(d.millis())); }
            catch (IllegalArgumentException e) { throw new SkriptException("Bad date format '" + s(a[1], c) + "'"); }
        }));

        // ---- effects ----
        Syntax.effect("log %strings%[ to %string%]", (c, a) -> Bus.error("[script " + c.script + "] " + Types.join(a[0].all(c)), null));

        Syntax.effect("replace %string% with %string% in %objects%", (c, a) -> {
            if (!a[2].changeable()) throw new SkriptException("Can only replace text inside a variable or property");
            List<Object> out = new ArrayList<>();
            for (Object o : a[2].all(c)) out.add(Types.str(o).replace(s(a[0], c), s(a[1], c)));
            a[2].change(c, Expr.Mode.SET, out);
        });
        Syntax.effect("sort %objects%", (c, a) -> {
            if (!a[0].changeable()) throw new SkriptException("Can only sort a variable or property");
            List<Object> l = new ArrayList<>(a[0].all(c));
            l.sort((x, y) -> { Integer k = Types.compare(x, y); return k != null ? k : Types.str(x).compareToIgnoreCase(Types.str(y)); });
            change(a[0], c, Expr.Mode.SET, l);
        });
        Syntax.effect("remove all %objects% from %objects%", (c, a) -> {
            if (!a[1].changeable()) throw new SkriptException("Can only remove from a variable or property");
            List<Object> v = a[0].all(c);
            if (a[1] instanceof Exprs.Var var) var.removeAll(c, v);
            else if (a[1].isList()) { List<Object> cur = new ArrayList<>(a[1].all(c)); cur.removeIf(x -> v.stream().anyMatch(o -> Types.equal(x, o))); a[1].change(c, Expr.Mode.SET, cur); }
            else a[1].change(c, Expr.Mode.REMOVE, v);
        });
        Syntax.effect("increase %objects% by %objects%", (c, a) -> modify(a[0], c, '+', a[1].one(c), "increase"));
        Syntax.effect("decrease %objects% by %objects%", (c, a) -> modify(a[0], c, '-', a[1].one(c), "decrease"));
        Syntax.effect("multiply %objects% by %objects%", (c, a) -> modify(a[0], c, '*', a[1].one(c), "multiply"));
        Syntax.effect("divide %objects% by %objects%", (c, a) -> modify(a[0], c, '/', a[1].one(c), "divide"));
        Syntax.effect("shuffle %objects%", (c, a) -> { List<Object> l = a[0].all(c); Collections.shuffle(l); change(a[0], c, Expr.Mode.SET, l); });

        // ---- conditions ----
        Syntax.cond("%objects% is set", (c, a) -> !a[0].all(c).isEmpty());
        Syntax.cond("%number% is between %number% and %number%", (c, a) -> { double v = n(a[0], c), x = n(a[1], c), y = n(a[2], c); return v >= Math.min(x, y) && v <= Math.max(x, y); });
        Syntax.cond("%number% is even", (c, a) -> ((long) n(a[0], c)) % 2 == 0);
        Syntax.cond("%number% is odd", (c, a) -> ((long) n(a[0], c)) % 2 != 0);
        Syntax.cond("chance of %number%\\%", (c, a) -> ThreadLocalRandom.current().nextDouble() * 100 < n(a[0], c));
        Syntax.cond("%objects% is true", (c, a) -> Types.truthy(a[0].one(c)));
        Syntax.cond("%objects% is false", (c, a) -> !Types.truthy(a[0].one(c)));
        Syntax.cond("%objects% contains %objects%", (c, a) -> {
            List<Object> l = a[0].all(c);
            if (l.size() == 1 && l.get(0) instanceof String str) { String needle = s(a[1], c).toLowerCase(Locale.ROOT); return str.toLowerCase(Locale.ROOT).contains(needle); }
            for (Object want : a[1].all(c)) { boolean found = false; for (Object o : l) if (Types.equal(o, want)) { found = true; break; } if (!found) return false; }
            return true;
        });
        Syntax.cond("%string% starts with %string%", (c, a) -> s(a[0], c).toLowerCase(Locale.ROOT).startsWith(s(a[1], c).toLowerCase(Locale.ROOT)));
        Syntax.cond("%string% ends with %string%", (c, a) -> s(a[0], c).toLowerCase(Locale.ROOT).endsWith(s(a[1], c).toLowerCase(Locale.ROOT)));
        Syntax.cond("%string% matches %string%", (c, a) -> {
            try { return s(a[0], c).matches(s(a[1], c)); }
            catch (java.util.regex.PatternSyntaxException e) { throw new SkriptException("Invalid regular expression '" + s(a[1], c) + "': " + e.getDescription()); }
        });

        // ---- expressions ----
        Syntax.expr("random integer between %number% and %number%", a -> Expr.fn(c -> { long x = (long) n(a[0], c), y = (long) n(a[1], c); return (double) ThreadLocalRandom.current().nextLong(Math.min(x, y), Math.max(x, y) + 1); }));
        Syntax.expr("random number between %number% and %number%", a -> Expr.fn(c -> { double x = n(a[0], c), y = n(a[1], c); return x + ThreadLocalRandom.current().nextDouble() * (y - x); }));
        Syntax.expr("(indexes|indices) of %objects%", a -> c -> { List<String> k = a[0].keys(c); return k == null ? new ArrayList<>() : new ArrayList<Object>(k); });
        Syntax.expr("integers from %number% to %number%", a -> c -> {
            long x = (long) n(a[0], c), y = (long) n(a[1], c);
            if (y - x > 1_000_000L) throw new SkriptException("Integer range too large (max 1,000,000 values)");
            List<Object> r = new ArrayList<>(); for (long k = x; k <= y; k++) r.add((double) k); return r;
        });
        Syntax.expr("sorted %objects%", a -> c -> { List<Object> l = new ArrayList<>(a[0].all(c)); l.sort((x, y) -> { Integer k = Types.compare(x, y); return k != null ? k : Types.str(x).compareToIgnoreCase(Types.str(y)); }); return l; });
        Syntax.expr("%string% parsed as (number|integer|decimal)", a -> Expr.fn(c -> Types.resolve("number", s(a[0], c))));
        Syntax.expr("%string% parsed as boolean", a -> Expr.fn(c -> Types.resolve("boolean", s(a[0], c))));
        Syntax.expr("%string% parsed as timespan", a -> Expr.fn(c -> Types.resolve("timespan", s(a[0], c))));
        Syntax.expr("%objects%.getTicks\\(\\)", a -> Expr.fn(c -> a[0].one(c) instanceof Types.Timespan t ? (Object) (double) t.ticks() : null));
        Syntax.expr("join %strings% with %string%", a -> Expr.fn(c -> { StringJoiner j = new StringJoiner(s(a[1], c)); for (Object o : a[0].all(c)) j.add(Types.str(o)); return j.toString(); }));
        Syntax.expr("split %string% at %string%", a -> c -> new ArrayList<>(Arrays.asList(s(a[0], c).split(Pattern.quote(s(a[1], c))))));
        Syntax.expr("(size|number) of %objects%", a -> Expr.fn(c -> {
            List<Object> l = a[0].all(c);
            if (l.size() == 1) { Integer n = Types.sizeOf(l.get(0)); if (n != null) return (double) n; }
            return (double) l.size();
        }));
        Syntax.expr("length of %string%", a -> Expr.fn(c -> { Object o = a[0].one(c); return o instanceof Types.Vector v ? (Object) v.length() : (Object) (double) s(a[0], c).length(); }));
        Syntax.expr("%string% in upper case", a -> Expr.fn(c -> s(a[0], c).toUpperCase(Locale.ROOT)));
        Syntax.expr("%string% in lower case", a -> Expr.fn(c -> s(a[0], c).toLowerCase(Locale.ROOT)));
        Syntax.expr("trimmed %string%", a -> Expr.fn(c -> s(a[0], c).trim()));
        Syntax.expr("capitalized %string%", a -> Expr.fn(c -> { String t = s(a[0], c); return t.isEmpty() ? t : Character.toUpperCase(t.charAt(0)) + t.substring(1); }));
        Syntax.expr("first %number% characters of %string%", a -> Expr.fn(c -> { String t = s(a[1], c); return t.substring(0, (int) Math.max(0, Math.min(t.length(), n(a[0], c)))); }));
        Syntax.expr("last %number% characters of %string%", a -> Expr.fn(c -> { String t = s(a[1], c); return t.substring(t.length() - (int) Math.max(0, Math.min(t.length(), n(a[0], c)))); }));
        Syntax.expr("index of %string% in %string%", a -> Expr.fn(c -> (double) (s(a[1], c).toLowerCase(Locale.ROOT).indexOf(s(a[0], c).toLowerCase(Locale.ROOT)) + 1)));
        Syntax.expr("%string% repeated %number% times", a -> Expr.fn(c -> s(a[0], c).repeat((int) Math.max(0, Math.min(1000, n(a[1], c))))));
        Syntax.expr("%number% rounded to %number% decimals", a -> Expr.fn(c -> { double m = Math.pow(10, n(a[1], c)); return Math.round(n(a[0], c) * m) / m; }));
        Syntax.expr("difference between %number% and %number%", a -> Expr.fn(c -> Math.abs(n(a[0], c) - n(a[1], c))));
        Syntax.expr("abs[olute value] of %number%", a -> Expr.fn(c -> Math.abs(n(a[0], c))));
        Syntax.expr("round[ed] %number%", a -> Expr.fn(c -> (double) Math.round(n(a[0], c))));
        Syntax.expr("floor of %number%", a -> Expr.fn(c -> Math.floor(n(a[0], c))));
        Syntax.expr("ceil[ing] of %number%", a -> Expr.fn(c -> Math.ceil(n(a[0], c))));
        Syntax.expr("sqrt of %number%", a -> Expr.fn(c -> Math.sqrt(n(a[0], c))));
        Syntax.expr("(min|minimum) of %numbers%", a -> Expr.fn(c -> a[0].all(c).stream().mapToDouble(Types::toNum).min().orElse(0)));
        Syntax.expr("(max|maximum) of %numbers%", a -> Expr.fn(c -> a[0].all(c).stream().mapToDouble(Types::toNum).max().orElse(0)));
        Syntax.expr("sum of %numbers%", a -> Expr.fn(c -> a[0].all(c).stream().mapToDouble(Types::toNum).sum()));
        Syntax.expr("first %number% (element|elements|object|objects|value|values) of %objects%", a -> new Expr() {
            public boolean isList() { return true; }
            public List<Object> all(Ctx c) { List<Object> l = a[1].all(c); int k = (int) Math.max(0, Math.min(l.size(), n(a[0], c))); return new ArrayList<>(l.subList(0, k)); }
        });
        Syntax.expr("last %number% (element|elements|object|objects|value|values) of %objects%", a -> new Expr() {
            public boolean isList() { return true; }
            public List<Object> all(Ctx c) { List<Object> l = a[1].all(c); int k = (int) Math.max(0, Math.min(l.size(), n(a[0], c))); return new ArrayList<>(l.subList(l.size() - k, l.size())); }
        });
        Syntax.expr("[a[n]] random (element|object|value|entry) (of|out of|from|in) %objects%", a -> Expr.fn(c -> { List<Object> l = a[0].all(c); return l.isEmpty() ? null : l.get(ThreadLocalRandom.current().nextInt(l.size())); }));
        Syntax.expr("first element of %objects%", a -> Expr.fn(c -> { List<Object> l = a[0].all(c); return l.isEmpty() ? null : l.get(0); }));
        Syntax.expr("last element of %objects%", a -> Expr.fn(c -> { List<Object> l = a[0].all(c); return l.isEmpty() ? null : l.get(l.size() - 1); }));
        Syntax.expr("reversed %objects%", a -> c -> { List<Object> l = a[0].all(c); Collections.reverse(l); return l; });
        Syntax.expr("subtext of %string% from %number% to %number%", a -> Expr.fn(c -> { String t = s(a[0], c); int x = Math.max(1, (int) n(a[1], c)), y = Math.min(t.length(), (int) n(a[2], c)); return x > y ? "" : t.substring(x - 1, y); }));
        Syntax.expr("(now|current time)", a -> Expr.fn(c -> (double) System.currentTimeMillis()));
        Syntax.expr("unix timestamp of now", a -> Expr.fn(c -> (double) (System.currentTimeMillis() / 1000)));
        Syntax.expr("%number% (ticks|tick)", a -> Expr.fn(c -> new Types.Timespan((long) n(a[0], c))));

        // ---- additional general-purpose collection, text and numeric syntax ----
        Syntax.expr("average of %numbers%", a -> Expr.fn(c -> {
            double[] v = a[0].all(c).stream().mapToDouble(Types::toNum).toArray();
            return v.length == 0 ? 0.0 : Arrays.stream(v).average().orElse(0.0);
        }));
        Syntax.expr("median of %numbers%", a -> Expr.fn(c -> {
            double[] v = a[0].all(c).stream().mapToDouble(Types::toNum).sorted().toArray();
            if (v.length == 0) return 0.0;
            int m = v.length / 2;
            return v.length % 2 == 1 ? v[m] : (v[m - 1] + v[m]) / 2.0;
        }));
        Syntax.expr("keys of %objects%", a -> c -> {
            List<String> keys = a[0].keys(c); return keys == null ? new ArrayList<>() : new ArrayList<>(keys);
        });
        Syntax.expr("values of %objects%", a -> c -> new ArrayList<>(a[0].all(c)));
        Syntax.expr("characters of %string%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>(); s(a[0], c).codePoints().forEach(cp -> out.add(new String(Character.toChars(cp)))); return out;
        }));
        Syntax.expr("character at %number% of %string%", a -> Expr.fn(c -> {
            String t = s(a[1], c); int i = (int) n(a[0], c) - 1;
            if (i < 0 || i >= t.length()) return null;
            return String.valueOf(t.charAt(i));
        }));
        Syntax.expr("clamp %number% between %number% and %number%", a -> Expr.fn(c -> {
            double lo = Math.min(n(a[1], c), n(a[2], c)), hi = Math.max(n(a[1], c), n(a[2], c));
            return Math.max(lo, Math.min(hi, n(a[0], c)));
        }));
        Syntax.expr("random boolean", a -> Expr.fn(c -> ThreadLocalRandom.current().nextBoolean()));
        Syntax.expr("%string% url encoded", a -> Expr.fn(c -> java.net.URLEncoder.encode(s(a[0], c), java.nio.charset.StandardCharsets.UTF_8)));
        Syntax.expr("%string% url decoded", a -> Expr.fn(c -> {
            try { return java.net.URLDecoder.decode(s(a[0], c), java.nio.charset.StandardCharsets.UTF_8); }
            catch (IllegalArgumentException ex) { throw new SkriptException("Invalid URL-encoded text"); }
        }));

        Syntax.effect("append %string% to %objects%", (c, a) -> {
            if (!a[1].changeable()) throw new SkriptException("Can only append text to a variable or property");
            List<Object> out = new ArrayList<>(); for (Object o : a[1].all(c)) out.add(Types.str(o) + s(a[0], c));
            a[1].change(c, Expr.Mode.SET, out);
        });
        Syntax.effect("prepend %string% to %objects%", (c, a) -> {
            if (!a[1].changeable()) throw new SkriptException("Can only prepend text to a variable or property");
            List<Object> out = new ArrayList<>(); for (Object o : a[1].all(c)) out.add(s(a[0], c) + Types.str(o));
            a[1].change(c, Expr.Mode.SET, out);
        });
        Syntax.effect("replace all %string% with %string% in %objects%", (c, a) -> {
            if (!a[2].changeable()) throw new SkriptException("Can only replace text inside a variable or property");
            List<Object> out = new ArrayList<>(); for (Object o : a[2].all(c)) out.add(Types.str(o).replace(s(a[0], c), s(a[1], c)));
            a[2].change(c, Expr.Mode.SET, out);
        });

        Syntax.cond("%objects% is empty", (c, a) -> isEmptyValue(a[0].all(c)));
        Syntax.cond("%objects% (is not|isn't|are not|aren't) empty", (c, a) -> !isEmptyValue(a[0].all(c)));
        Syntax.cond("%number% is positive", (c, a) -> n(a[0], c) > 0);
        Syntax.cond("%number% is negative", (c, a) -> n(a[0], c) < 0);
        Syntax.cond("%objects% is not set", (c, a) -> a[0].all(c).isEmpty());

        // ---- advanced standard-library functions (pure, deterministic except random helpers) ----
        Syntax.expr("power of %number% to %number%", a -> Expr.fn(c -> Math.pow(n(a[0], c), n(a[1], c))));
        Syntax.expr("modulo of %number% by %number%", a -> Expr.fn(c -> {
            double divisor = n(a[1], c); if (divisor == 0) return Double.NaN;
            return ((n(a[0], c) % divisor) + divisor) % divisor;
        }));
        Syntax.expr("sign of %number%", a -> Expr.fn(c -> (double) Double.compare(n(a[0], c), 0.0)));
        Syntax.expr("sine of %number%", a -> Expr.fn(c -> Math.sin(n(a[0], c))));
        Syntax.expr("cosine of %number%", a -> Expr.fn(c -> Math.cos(n(a[0], c))));
        Syntax.expr("tangent of %number%", a -> Expr.fn(c -> Math.tan(n(a[0], c))));
        Syntax.expr("arcsine of %number%", a -> Expr.fn(c -> Math.asin(n(a[0], c))));
        Syntax.expr("arccosine of %number%", a -> Expr.fn(c -> Math.acos(n(a[0], c))));
        Syntax.expr("arctangent of %number%", a -> Expr.fn(c -> Math.atan(n(a[0], c))));
        Syntax.expr("natural logarithm of %number%", a -> Expr.fn(c -> Math.log(n(a[0], c))));
        Syntax.expr("base ten logarithm of %number%", a -> Expr.fn(c -> Math.log10(n(a[0], c))));
        Syntax.expr("exponential of %number%", a -> Expr.fn(c -> Math.exp(n(a[0], c))));
        Syntax.expr("is finite number %number%", a -> Expr.fn(c -> Double.isFinite(n(a[0], c))));
        Syntax.expr("is NaN number %number%", a -> Expr.fn(c -> Double.isNaN(n(a[0], c))));
        Syntax.expr("count occurrences of %string% in %string%", a -> Expr.fn(c -> {
            String needle = s(a[0], c), haystack = s(a[1], c);
            if (needle.isEmpty()) return 0.0;
            int count = 0, at = 0;
            while ((at = haystack.indexOf(needle, at)) >= 0) { count++; at += 1; }
            return (double) count;
        }));
        Syntax.expr("regex replace %string% in %string% with %string%", a -> Expr.fn(c -> {
            try { return s(a[1], c).replaceAll(s(a[0], c), s(a[2], c)); }
            catch (PatternSyntaxException ex) { throw new SkriptException("Invalid regular expression: " + ex.getDescription()); }
        }));
        Syntax.expr("regex match %string% in %string%", a -> Expr.fn(c -> {
            try { return Pattern.compile(s(a[0], c)).matcher(s(a[1], c)).find(); }
            catch (PatternSyntaxException ex) { throw new SkriptException("Invalid regular expression: " + ex.getDescription()); }
        }));
        Syntax.expr("left padded %string% to length %number% with %string%", a -> Expr.fn(c -> pad(s(a[0], c), (int) n(a[1], c), s(a[2], c), true)));
        Syntax.expr("right padded %string% to length %number% with %string%", a -> Expr.fn(c -> pad(s(a[0], c), (int) n(a[1], c), s(a[2], c), false)));
        Syntax.expr("title case of %string%", a -> Expr.fn(c -> {
            StringBuilder out = new StringBuilder(); boolean start = true;
            for (int i = 0; i < s(a[0], c).length(); i++) {
                char ch = s(a[0], c).charAt(i);
                out.append(start ? Character.toTitleCase(ch) : Character.toLowerCase(ch));
                start = !Character.isLetterOrDigit(ch);
            }
            return out.toString();
        }));
        Syntax.expr("string reversed %string%", a -> Expr.fn(c -> new StringBuilder(s(a[0], c)).reverse().toString()));
        Syntax.expr("absolute difference between %number% and %number%", a -> Expr.fn(c -> Math.abs(n(a[0], c) - n(a[1], c))));
        Syntax.expr("percentage %number% of %number%", a -> Expr.fn(c -> n(a[0], c) * n(a[1], c) / 100.0));
        Syntax.expr("percentage change from %number% to %number%", a -> Expr.fn(c -> {
            double from = n(a[0], c); return from == 0 ? (n(a[1], c) == 0 ? 0.0 : Double.POSITIVE_INFINITY) : ((n(a[1], c) - from) / Math.abs(from)) * 100.0;
        }));

        // ---- syntax set: additional general-purpose expressions ----
        Syntax.expr("degrees of %number%", a -> Expr.fn(c -> Math.toDegrees(n(a[0], c))));
        Syntax.expr("radians of %number%", a -> Expr.fn(c -> Math.toRadians(n(a[0], c))));
        Syntax.expr("hypotenuse of %number% and %number%", a -> Expr.fn(c -> Math.hypot(n(a[0], c), n(a[1], c))));
        Syntax.expr("factorial of %number%", a -> Expr.fn(c -> {
            double raw = n(a[0], c); if (raw < 0 || raw != Math.rint(raw) || raw > 170) throw new SkriptException("Factorial requires an integer from 0 to 170");
            double result = 1; for (int i = 2; i <= (int) raw; i++) result *= i; return result;
        }));
        Syntax.expr("greatest common divisor of %number% and %number%", a -> Expr.fn(c -> {
            BigInteger x = BigInteger.valueOf(exactLong(n(a[0], c))).abs(), y = BigInteger.valueOf(exactLong(n(a[1], c))).abs();
            return x.gcd(y).doubleValue();
        }));
        Syntax.expr("least common multiple of %number% and %number%", a -> Expr.fn(c -> {
            BigInteger x = BigInteger.valueOf(exactLong(n(a[0], c))), y = BigInteger.valueOf(exactLong(n(a[1], c)));
            if (x.signum() == 0 || y.signum() == 0) return 0.0;
            return x.divide(x.gcd(y)).multiply(y).abs().doubleValue();
        }));
        Syntax.expr("lerp from %number% to %number% by %number%", a -> Expr.fn(c -> n(a[0], c) + (n(a[1], c) - n(a[0], c)) * n(a[2], c)));
        Syntax.expr("midpoint between %number% and %number%", a -> Expr.fn(c -> (n(a[0], c) + n(a[1], c)) / 2.0));
        Syntax.expr("square root of %number%", a -> Expr.fn(c -> Math.sqrt(n(a[0], c))));
        Syntax.expr("cube root of %number%", a -> Expr.fn(c -> Math.cbrt(n(a[0], c))));
        Syntax.expr("binary representation of %number%", a -> Expr.fn(c -> Long.toBinaryString(exactLong(n(a[0], c)))));
        Syntax.expr("hexadecimal representation of %number%", a -> Expr.fn(c -> Long.toHexString(exactLong(n(a[0], c)))));
        Syntax.expr("substring before %string% in %string%", a -> Expr.fn(c -> { String v = s(a[1], c), q = s(a[0], c); int i = v.indexOf(q); return i < 0 ? "" : v.substring(0, i); }));
        Syntax.expr("substring after %string% in %string%", a -> Expr.fn(c -> { String v = s(a[1], c), q = s(a[0], c); int i = v.indexOf(q); return i < 0 ? "" : v.substring(i + q.length()); }));
        Syntax.expr("replace first %string% with %string% in %string%", a -> Expr.fn(c -> s(a[2], c).replaceFirst(Pattern.quote(s(a[0], c)), Matcher.quoteReplacement(s(a[1], c)))));
        Syntax.expr("word %number% of %string%", a -> Expr.fn(c -> { String[] words = s(a[1], c).trim().isEmpty() ? new String[0] : s(a[1], c).trim().split("\\s+"); int i = (int) n(a[0], c) - 1; return i >= 0 && i < words.length ? words[i] : null; }));

        // ---- syntax set: additional conditions ----
        Syntax.cond("%number% is (a|an) integer", (c, a) -> Double.isFinite(n(a[0], c)) && n(a[0], c) == Math.rint(n(a[0], c)));
        Syntax.cond("%number% is not (a|an) integer", (c, a) -> !Double.isFinite(n(a[0], c)) || n(a[0], c) != Math.rint(n(a[0], c)));
        Syntax.cond("%number% is divisible by %number%", (c, a) -> { double d = n(a[1], c); return d != 0 && n(a[0], c) % d == 0; });
        Syntax.cond("%string% contains (case sensitive|exactly) %string%", (c, a) -> s(a[0], c).contains(s(a[1], c)));
        Syntax.cond("%string% is alphanumeric", (c, a) -> !s(a[0], c).isEmpty() && s(a[0], c).codePoints().allMatch(Character::isLetterOrDigit));
        Syntax.cond("%string% is numeric", (c, a) -> { try { Double.parseDouble(s(a[0], c).trim()); return true; } catch (NumberFormatException ex) { return false; } });
        Syntax.cond("%string% is (a|an) valid regular expression", (c, a) -> { try { Pattern.compile(s(a[0], c)); return true; } catch (PatternSyntaxException ex) { return false; } });

        // ---- syntax set: additional effects ----
        Syntax.effect("swap %objects% with %objects%", (c, a) -> {
            if (!a[0].changeable() || !a[1].changeable()) throw new SkriptException("Both values must be changeable variables or properties");
            List<Object> left = new ArrayList<>(a[0].all(c)), right = new ArrayList<>(a[1].all(c));
            a[0].change(c, Expr.Mode.SET, right); a[1].change(c, Expr.Mode.SET, left);
        });

        // General-purpose SkFabric expression extensions; these are not counted as Pumpkin catalog parity.
        ExtraBasicExpressions.register();
        ExtraMathExpressions.register();
        ExtraUtilityExpressions.register();
        SkriptNativeSyntax.register();
        AdditionalSyntax.register();
        // Source-derived Pumpkin expressions are registered last to avoid broad entity/data expressions shadowing core syntax.
        PumpkinContextExpressions.register();
    }


    private static void typeCheck(String type, java.util.function.Predicate<Object> test) {
        Syntax.cond("%objects% (is|are) (a|an) " + type, (c, a) -> {
            List<Object> l = a[0].all(c);
            if (l.isEmpty()) return false;
            for (Object o : l) if (!test.test(o)) return false;
            return true;
        });
    }
    public static void registerFallbacks() {
        AdditionalSyntax.registerLate();
        SwitchCaseSyntax.register();
        ExtraTextVectorSyntax.registerLate();
        PumpkinBatch10.registerFallbacks();
        PumpkinContextExpressions.registerLate();
        // after every Minecraft condition so "custom item %string% exists" and friends keep priority
        Syntax.cond("%objects% (exists|exist)", (c, a) -> !a[0].all(c).isEmpty());
        Syntax.cond("%objects% (doesn't exist|does not exist|don't exist|do not exist)", (c, a) -> a[0].all(c).isEmpty());
        Syntax.cond("%objects% (is|are) in %objects%", (c, a) -> {
            Object left = a[0].one(c);
            List<Object> right = a[1].all(c);
            if (left == null) return false;
            if (right.size() == 1 && right.get(0) instanceof CharSequence hay && left instanceof CharSequence needle)
                return hay.toString().toLowerCase(Locale.ROOT).contains(needle.toString().toLowerCase(Locale.ROOT));
            for (Object r : right) if (Types.equal(left, r)) return true;
            return false;
        });
        typeCheck("number", o -> o instanceof Number);
        typeCheck("integer", o -> o instanceof Number n && n.doubleValue() == Math.rint(n.doubleValue()) && !Double.isInfinite(n.doubleValue()));
        typeCheck("text", o -> o instanceof CharSequence);
        typeCheck("string", o -> o instanceof CharSequence);
        typeCheck("boolean", o -> o instanceof Boolean);
        typeCheck("timespan", o -> o instanceof Types.Timespan);
        typeCheck("date", o -> o instanceof Types.Date);
        // comparison conditions (must come after every Minecraft-specific "%x% is ..." condition)
        Syntax.cond("%objects% (>=|is at least|is greater than or equal to) %objects%", (c, a) -> cmp(a, c, 1));
        Syntax.cond("%objects% (<=|is at most|is less than or equal to) %objects%", (c, a) -> cmp(a, c, 2));
        Syntax.cond("%objects% (>|is greater than|is more than|is above) %objects%", (c, a) -> cmp(a, c, 3));
        Syntax.cond("%objects% (<|is less than|is smaller than|is below) %objects%", (c, a) -> cmp(a, c, 4));
        Syntax.cond("%objects% (=|==|is equal to|are equal to|is|are) %objects%", (c, a) -> {
            Object l = a[0].one(c);
            List<Object> rs = a[1].all(c);
            if (l == null) return rs.isEmpty();
            for (Object r : rs) if (Types.equal(l, r)) return true;
            return false;
        });

        // change effects
        Syntax.effect("toggle %objects%", (c, a) -> {
            if (!a[0].changeable()) throw new SkriptException("Can only toggle a variable or property");
            List<Object> current = a[0].all(c); Object value = current.isEmpty() ? Boolean.FALSE : current.get(0);
            a[0].change(c, Expr.Mode.SET, List.of(!Types.truthy(value)));
        });
        Syntax.effect("set %objects% to %objects%", (c, a) -> change(a[0], c, Expr.Mode.SET, a[1].all(c)));
        Syntax.effect("add %objects% to %objects%", (c, a) -> change(a[1], c, Expr.Mode.ADD, a[0].all(c)));
        Syntax.effect("(remove|subtract) %objects% from %objects%", (c, a) -> change(a[1], c, Expr.Mode.REMOVE, a[0].all(c)));
        Syntax.effect("(delete|clear|reset) %objects%", (c, a) -> change(a[0], c, Expr.Mode.DELETE, List.of()));
    }

    private static long exactLong(double value) {
        if (!Double.isFinite(value) || value != Math.rint(value) || value < Long.MIN_VALUE || value > Long.MAX_VALUE)
            throw new SkriptException("Expected a finite whole number in the 64-bit integer range");
        return (long) value;
    }
    private static String pad(String value, int requestedLength, String fill, boolean left) {
        int length = Math.max(0, Math.min(100_000, requestedLength));
        if (value.length() >= length) return value;
        if (fill.isEmpty()) throw new SkriptException("Padding text cannot be empty");
        StringBuilder padding = new StringBuilder();
        while (padding.length() < length - value.length()) padding.append(fill);
        String p = padding.substring(0, length - value.length());
        return left ? p + value : value + p;
    }

    /** increase/decrease/multiply/divide: applies the operation to every current value (unset counts as 0). */
    private static void modify(Expr target, Ctx c, char op, Object by, String verb) {
        if (!target.changeable()) throw new SkriptException("Can only " + verb + " a variable or property");
        if (by == null) throw new SkriptException("Missing value to " + verb + " by");
        List<Object> cur = target.all(c), res = new ArrayList<>();
        if (cur.isEmpty()) cur = List.of(0.0);
        for (Object o : cur) res.add(new Exprs.Arith(op, Expr.constant(o), Expr.constant(by)).one(c));
        target.change(c, Expr.Mode.SET, res);
    }


    /** True for an empty list, an empty text, or a list holding only empty texts. */
    static boolean isEmptyValue(List<Object> l) {
        if (l.isEmpty()) return true;
        for (Object o : l) { if (!(o instanceof CharSequence cs) || cs.length() != 0) return false; }
        return true;
    }
    public static void change(Expr target, Ctx c, Expr.Mode m, List<Object> v) {
        if (!target.changeable()) throw new SkriptException("This can't be changed");
        target.change(c, m, v);
    }

    private static boolean cmp(Expr[] a, Ctx c, int kind) {
        Object l = a[0].one(c), r = a[1].one(c);
        Integer k = Types.compare(l, r);
        if (k == null) return false;
        return switch (kind) { case 1 -> k >= 0; case 2 -> k <= 0; case 3 -> k > 0; default -> k < 0; };
    }
}
