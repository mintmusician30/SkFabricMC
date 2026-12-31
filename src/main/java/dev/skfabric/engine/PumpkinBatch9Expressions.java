package dev.skfabric.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Pumpkin catalog Batch 8, pure-engine expression records (190, 194, 219, 227, 243, 247, 260,
 * 278, 295, 322, 344). Each pattern variant is registered explicitly (no shared
 * tag-dispatch) so the behaviour of every catalog variant is unambiguous. No Minecraft types.
 */
public final class PumpkinBatch9Expressions {
    private PumpkinBatch9Expressions() {}
    private static Expr arg(Expr[] a, int i) { return i < a.length ? a[i] : null; }
    private static String s(Expr e, Ctx c) { Object o = e.one(c); return o == null ? null : Types.str(o); }
    private static double n(Expr e, Ctx c) { return Types.toNum(e.one(c)); }
    private static final int MAX_RANDOM = 10_000;

    public static void register() {
        // Record 190: digest hashing, lowercase hex.
        hash("MD5", "MD5"); hash("SHA-256", "SHA-256"); hash("SHA-384", "SHA-384"); hash("SHA-512", "SHA-512");

        // Record 219: unit direction vector from yaw/pitch (Minecraft look-vector convention).
        Syntax.expr("[a[n]] [new] vector (from|with) yaw %number% and pitch %number%", a -> Expr.fn(c -> fromYawPitch(1, n(a[0], c), n(a[1], c))));
        Syntax.expr("[a[n]] [new] vector (from|with) pitch %number% and yaw %number%", a -> Expr.fn(c -> fromYawPitch(1, n(a[1], c), n(a[0], c))));
        // Record 194: spherical vector = radius * direction(yaw, pitch).
        Syntax.expr("[a[n]] [new] spherical vector [(from|with)] [radius] %number%, [yaw] %number%(,[ and]| and) [pitch] %number%",
                a -> Expr.fn(c -> fromYawPitch(n(a[0], c), n(a[1], c), n(a[2], c))));

        // Record 227: JVM memory in megabytes.
        Runtime rt = Runtime.getRuntime();
        Syntax.expr("[the] [server] free (memory|ram)", a -> Expr.fn(c -> (double) (rt.freeMemory() / 1_048_576L)));
        Syntax.expr("[the] [server] max[imum] (memory|ram)", a -> Expr.fn(c -> (double) (rt.maxMemory() / 1_048_576L)));
        Syntax.expr("[the] [server] total (memory|ram)", a -> Expr.fn(c -> (double) (rt.totalMemory() / 1_048_576L)));

        // Record 247: random integers/numbers in an inclusive/continuous range.
        Syntax.expr("%integer% random integers (from|between) %number% (to|and) %number%", a -> c -> randomInts((int) n(a[0], c), n(a[1], c), n(a[2], c)));
        Syntax.expr("%integer% random numbers (from|between) %number% (to|and) %number%", a -> c -> randomNums((int) n(a[0], c), n(a[1], c), n(a[2], c)));
        Syntax.expr("[a[n]] random integer (from|between) %number% (to|and) %number%", a -> c -> randomInts(1, n(a[0], c), n(a[1], c)));
        Syntax.expr("[a[n]] random number (from|between) %number% (to|and) %number%", a -> c -> randomNums(1, n(a[0], c), n(a[1], c)));

        // Record 260: radians <-> degrees.
        Syntax.expr("%numbers% in deg[ree][s]", a -> c -> mapNums(a[0].all(c), Math::toDegrees));
        Syntax.expr("%numbers% in rad[ian][s]", a -> c -> mapNums(a[0].all(c), Math::toRadians));

        // Record 322: random characters between two characters.
        Syntax.expr("%integer% random alphanumeric characters (from|between) %string% (to|and) %string%", a -> c -> randomChars((int) n(a[0], c), s(a[1], c), s(a[2], c), true));
        Syntax.expr("%integer% random characters (from|between) %string% (to|and) %string%", a -> c -> randomChars((int) n(a[0], c), s(a[1], c), s(a[2], c), false));
        Syntax.expr("[a[n]] random alphanumeric character (from|between) %string% (to|and) %string%", a -> c -> randomChars(1, s(a[0], c), s(a[1], c), true));
        Syntax.expr("[a[n]] random character (from|between) %string% (to|and) %string%", a -> c -> randomChars(1, s(a[0], c), s(a[1], c), false));

        // Record 278: case conversions (lenient forms keep inner capitals; strict lowercases the rest).
        Syntax.expr("%strings% in camel[ ]case", a -> c -> mapStr(a[0].all(c), x -> camel(x, false, false)));
        Syntax.expr("camel[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> camel(x, false, false)));
        Syntax.expr("%strings% in strict camel[ ]case", a -> c -> mapStr(a[0].all(c), x -> camel(x, false, true)));
        Syntax.expr("strict camel[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> camel(x, false, true)));
        Syntax.expr("%strings% in pascal[ ]case", a -> c -> mapStr(a[0].all(c), x -> camel(x, true, false)));
        Syntax.expr("pascal[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> camel(x, true, false)));
        Syntax.expr("%strings% in strict pascal[ ]case", a -> c -> mapStr(a[0].all(c), x -> camel(x, true, true)));
        Syntax.expr("strict pascal[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> camel(x, true, true)));
        for (String[] k : new String[][]{{"snake", "_"}, {"kebab", "-"}}) {
            String name = k[0], sep = k[1];
            Syntax.expr("%strings% in " + name + "[ ]case", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 1)));
            Syntax.expr(name + "[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 1)));
            Syntax.expr("%strings% in lower[ ]" + name + "[ ]case", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 1)));
            Syntax.expr("lower[ ]" + name + "[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 1)));
            Syntax.expr("%strings% in upper[ ]" + name + "[ ]case", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 2)));
            Syntax.expr("upper[ ]" + name + "[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 2)));
            Syntax.expr("%strings% in capital[ ]" + name + "[ ]case", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 3)));
            Syntax.expr("capital[ ]" + name + "[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> delimited(x, sep, 3)));
        }
        Syntax.expr("%strings% in screaming[ ]snake[ ]case", a -> c -> mapStr(a[0].all(c), x -> delimited(x, "_", 2)));
        Syntax.expr("screaming[ ]snake[ ]case %strings%", a -> c -> mapStr(a[0].all(c), x -> delimited(x, "_", 2)));

        // Record 295: substring / character access (1-based, inclusive, clamped).
        Syntax.expr("[the] (part|sub[ ](text|string)) of %strings% (between|from) (index|indices|character|characters|) %number% (and|to) (index|character|) %number%",
                a -> c -> mapStr(a[0].all(c), x -> between(x, (int) n(a[1], c), (int) n(a[2], c))));
        Syntax.expr("[the] first %number% characters of %strings%", a -> c -> mapStr(a[1].all(c), x -> firstChars(x, (int) n(a[0], c))));
        Syntax.expr("[the] last %number% characters of %strings%", a -> c -> mapStr(a[1].all(c), x -> lastChars(x, (int) n(a[0], c))));
        Syntax.expr("[the] first character of %strings%", a -> c -> mapStr(a[0].all(c), x -> firstChars(x, 1)));
        Syntax.expr("[the] last character of %strings%", a -> c -> mapStr(a[0].all(c), x -> lastChars(x, 1)));
        Syntax.expr("[the] character[s] at [(index|position|indexes|indices|positions)] %numbers% (in|of) %strings%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object str : a[1].all(c)) { String x = Types.str(str);
                for (Object idx : a[0].all(c)) { int i = (int) Types.toNum(idx); if (i >= 1 && i <= x.length()) out.add(String.valueOf(x.charAt(i - 1))); } }
            return out; });

        // Record 243: positions of a substring (1-based; none -> no value).
        Syntax.expr("[the] first (position|index) of [[the] value] %string% in %string%", a -> Expr.fn(c -> firstIndex(s(a[1], c), s(a[0], c))));
        Syntax.expr("[the] last (position|index) of [[the] value] %string% in %string%", a -> Expr.fn(c -> { String h = s(a[1], c), nd = s(a[0], c); if (h == null || nd == null) return null; int i = h.lastIndexOf(nd); return i < 0 ? null : (Object) (double) (i + 1); }));
        Syntax.expr("[the] all (positions|indices|indexes) of [[the] value] %string% in %string%", a -> c -> allIndexes(s(a[1], c), s(a[0], c)));

        // Record 344: time between now and a date, as a timespan.
        Syntax.expr("[the] time since %dates%", a -> Expr.fn(c -> { Object o = a[0].one(c); if (!(o instanceof Types.Date d)) return null; return new Types.Timespan(Math.max(0, (System.currentTimeMillis() - d.millis()) / 50)); }));
        Syntax.expr("[the] (time remaining|remaining time) until %dates%", a -> Expr.fn(c -> { Object o = a[0].one(c); if (!(o instanceof Types.Date d)) return null; return new Types.Timespan(Math.max(0, (d.millis() - System.currentTimeMillis()) / 50)); }));
    }

    private static void hash(String label, String algorithm) {
        String p = "%strings% hash[ed] with " + label;
        Syntax.expr(p, a -> c -> {
            List<Object> out = new ArrayList<>();
            try {
                MessageDigest md = MessageDigest.getInstance(algorithm);
                for (Object o : a[0].all(c)) {
                    byte[] d = md.digest(Types.str(o).getBytes(StandardCharsets.UTF_8));
                    StringBuilder sb = new StringBuilder(); for (byte b : d) sb.append(String.format("%02x", b));
                    out.add(sb.toString());
                }
            } catch (NoSuchAlgorithmException e) { throw new SkriptException("Hash algorithm unavailable: " + algorithm); }
            return out; });
    }
    static Types.Vector fromYawPitch(double radius, double yaw, double pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch), cp = Math.cos(p);
        return new Types.Vector(radius * -cp * Math.sin(y), radius * -Math.sin(p), radius * cp * Math.cos(y));
    }
    private static List<Object> randomInts(int count, double lo, double hi) {
        if (count < 0 || count > MAX_RANDOM) throw new SkriptException("Random count must be between 0 and " + MAX_RANDOM);
        long min = (long) Math.ceil(Math.min(lo, hi)), max = (long) Math.floor(Math.max(lo, hi));
        List<Object> out = new ArrayList<>(); if (min > max) return out;
        for (int i = 0; i < count; i++) out.add((double) ThreadLocalRandom.current().nextLong(min, max + 1));
        return out;
    }
    private static List<Object> randomNums(int count, double lo, double hi) {
        if (count < 0 || count > MAX_RANDOM) throw new SkriptException("Random count must be between 0 and " + MAX_RANDOM);
        double min = Math.min(lo, hi), max = Math.max(lo, hi);
        if (Double.isNaN(min) || Double.isNaN(max) || Double.isInfinite(max - min)) return new ArrayList<>();
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(min == max ? min : ThreadLocalRandom.current().nextDouble(min, max));
        return out;
    }
    private static List<Object> mapNums(List<Object> in, java.util.function.DoubleUnaryOperator f) {
        List<Object> out = new ArrayList<>(); for (Object o : in) out.add(f.applyAsDouble(Types.toNum(o))); return out;
    }
    private static List<Object> mapStr(List<Object> in, java.util.function.UnaryOperator<String> f) {
        List<Object> out = new ArrayList<>(); for (Object o : in) out.add(f.apply(Types.str(o))); return out;
    }
    private static List<Object> randomChars(int count, String from, String to, boolean alnum) {
        if (count < 0 || count > MAX_RANDOM) throw new SkriptException("Random count must be between 0 and " + MAX_RANDOM);
        if (from == null || to == null || from.isEmpty() || to.isEmpty()) return new ArrayList<>();
        int lo = Math.min(from.codePointAt(0), to.codePointAt(0)), hi = Math.max(from.codePointAt(0), to.codePointAt(0));
        List<Integer> pool = new ArrayList<>();
        if (hi - lo > 0x20000) throw new SkriptException("Character range too large");
        for (int cp = lo; cp <= hi; cp++) if (!alnum || Character.isLetterOrDigit(cp)) pool.add(cp);
        List<Object> out = new ArrayList<>(); if (pool.isEmpty()) return out;
        for (int i = 0; i < count; i++) out.add(new String(Character.toChars(pool.get(ThreadLocalRandom.current().nextInt(pool.size())))));
        return out;
    }
    /** Splits on non-alphanumerics, lower->upper camel boundaries and digit boundaries. */
    static List<String> words(String in) {
        List<String> out = new ArrayList<>(); StringBuilder cur = new StringBuilder();
        for (int i = 0; i < in.length(); i++) {
            char ch = in.charAt(i);
            if (!Character.isLetterOrDigit(ch)) { if (cur.length() > 0) { out.add(cur.toString()); cur.setLength(0); } continue; }
            if (cur.length() > 0) {
                char prev = cur.charAt(cur.length() - 1);
                boolean boundary = Character.isLowerCase(prev) && Character.isUpperCase(ch)
                        || Character.isUpperCase(prev) && Character.isUpperCase(ch) && i + 1 < in.length() && Character.isLowerCase(in.charAt(i + 1));
                if (boundary) { out.add(cur.toString()); cur.setLength(0); }
            }
            cur.append(ch);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
    private static String cap(String w, boolean lowerRest) {
        String r = lowerRest ? w.toLowerCase(Locale.ROOT) : w;
        return r.isEmpty() ? r : r.substring(0, 1).toUpperCase(Locale.ROOT) + r.substring(1);
    }
    static String camel(String in, boolean pascal, boolean strict) {
        StringBuilder sb = new StringBuilder(); int i = 0;
        for (String w : words(in)) {
            boolean shout = w.length() > 1 && w.equals(w.toUpperCase(Locale.ROOT)) && !w.chars().allMatch(Character::isDigit);
            boolean lowerRest = strict || shout;
            if (i == 0 && !pascal) sb.append(lowerRest ? w.toLowerCase(Locale.ROOT) : lowerFirst(w));
            else sb.append(cap(w, lowerRest));
            i++;
        }
        return sb.toString();
    }
    private static String lowerFirst(String w) { return w.isEmpty() ? w : w.substring(0, 1).toLowerCase(Locale.ROOT) + w.substring(1); }
    /** mode 1 = lower, 2 = upper, 3 = capital (each word capitalised). */
    static String delimited(String in, String sep, int mode) {
        List<String> out = new ArrayList<>();
        for (String w : words(in)) out.add(mode == 1 ? w.toLowerCase(Locale.ROOT) : mode == 2 ? w.toUpperCase(Locale.ROOT) : cap(w, true));
        return String.join(sep, out);
    }
    static String between(String x, int from, int to) {
        if (x.isEmpty()) return x;
        int lo = Math.max(1, Math.min(from, to)), hi = Math.min(x.length(), Math.max(from, to));
        return lo > hi ? "" : x.substring(lo - 1, hi);
    }
    private static String firstChars(String x, int n) { return n <= 0 ? "" : x.substring(0, Math.min(n, x.length())); }
    private static String lastChars(String x, int n) { return n <= 0 ? "" : x.substring(Math.max(0, x.length() - n)); }
    private static Object firstIndex(String hay, String needle) {
        if (hay == null || needle == null) return null; int i = hay.indexOf(needle); return i < 0 ? null : (Object) (double) (i + 1);
    }
    private static List<Object> allIndexes(String hay, String needle) {
        List<Object> out = new ArrayList<>(); if (hay == null || needle == null || needle.isEmpty()) return out;
        for (int i = hay.indexOf(needle); i >= 0; i = hay.indexOf(needle, i + 1)) out.add((double) (i + 1));
        return out;
    }
    private static List<Object> sequence(int n) { List<Object> out = new ArrayList<>(); for (int i = 1; i <= n; i++) out.add((double) i); return out; }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<Object> sortedIndices(List<Object> values, boolean descending) {
        List<Integer> idx = new ArrayList<>(); for (int i = 0; i < values.size(); i++) idx.add(i);
        Comparator<Integer> cmp = (x, y) -> {
            Object p = values.get(x), q = values.get(y);
            if (p instanceof Number && q instanceof Number) return Double.compare(((Number) p).doubleValue(), ((Number) q).doubleValue());
            if (p instanceof Comparable && p.getClass() == q.getClass()) return ((Comparable) p).compareTo(q);
            return Types.str(p).compareTo(Types.str(q));
        };
        idx.sort(descending ? cmp.reversed() : cmp);
        List<Object> out = new ArrayList<>(); for (int i : idx) out.add((double) (i + 1)); return out;
    }
}
