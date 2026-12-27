package dev.skfabric.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Batch 20, pure engine: literal catalog forms missing from earlier batches (hash with, N% of, degrees/radians, lenient/strict camel and pascal case). */
public final class PumpkinBatch20 {
    private PumpkinBatch20() {}

    private static List<Object> map(Expr e, Ctx c, java.util.function.Function<Object, Object> f) {
        List<Object> out = new ArrayList<>(); for (Object o : e.all(c)) out.add(f.apply(o)); return out;
    }
    private static String hex(String s, String alg) {
        try {
            byte[] d = MessageDigest.getInstance(alg).digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder(); for (byte x : d) b.append(String.format("%02x", x)); return b.toString();
        } catch (Exception e) { throw new SkriptException("Unsupported hash algorithm " + alg); }
    }
    private static String camel(String s, boolean pascal) {
        String[] w = s.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replaceAll("[^\\p{L}\\p{N}]+", " ").trim().toLowerCase(Locale.ROOT).split("\\s+");
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < w.length; i++) if (!w[i].isEmpty()) b.append(i > 0 || pascal ? Character.toUpperCase(w[i].charAt(0)) + w[i].substring(1) : w[i]);
        return b.toString();
    }

    public static void register() {
        for (String alg : new String[]{"MD5", "SHA-256", "SHA-384", "SHA-512"})
            Syntax.expr("%strings% hash with " + alg, a -> c -> map(a[0], c, v -> hex(Types.str(v), alg)));
        Syntax.expr("%number%\\% of %numbers%", a -> c -> { double p = Types.toNum(a[0].one(c)); return map(a[1], c, v -> Types.toNum(v) * p / 100.0); });
        for (boolean pascal : new boolean[]{false, true}) {
            String n = pascal ? "pascal" : "camel";
            Syntax.expr("%strings% in [(lenient|strict) ]" + n + " case", a -> c -> map(a[0], c, v -> camel(Types.str(v), pascal)));
            Syntax.expr("[(lenient|strict) ]" + n + " case %strings%", a -> c -> map(a[0], c, v -> camel(Types.str(v), pascal)));
        }
    }
}
