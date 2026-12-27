package dev.skfabric.engine;

import java.util.*;

/** Per-script execution profiling for /skript timings and /skript stats. Server-thread only. */
public final class Prof {
    private Prof() {}
    public static final class Stat { public long runs, nanos, maxNanos, errors, aborts; }
    private static final Map<String, Stat> S = new TreeMap<>();
    public static volatile boolean enabled = true;

    public static void record(String script, long nanos, Throwable err) {
        if (!enabled) return;
        Stat s = S.computeIfAbsent(script == null ? "?" : script, k -> new Stat());
        s.runs++; s.nanos += nanos; s.maxNanos = Math.max(s.maxNanos, nanos);
        if (err != null) {
            s.errors++;
            String m = String.valueOf(err.getMessage());
            if (m.contains("execution budget") || m.contains("ran longer") || m.contains("call depth")) s.aborts++;
        }
    }
    public static Map<String, Stat> snapshot() { return new TreeMap<>(S); }
    public static void reset() { S.clear(); }
    public static long totalAborts() { long n = 0; for (Stat s : S.values()) n += s.aborts; return n; }

    public static List<String> report() {
        List<String> out = new ArrayList<>();
        List<Map.Entry<String, Stat>> es = new ArrayList<>(S.entrySet());
        es.sort((a, b) -> Long.compare(b.getValue().nanos, a.getValue().nanos));
        if (es.isEmpty()) out.add("No script has run yet.");
        for (var e : es) {
            Stat s = e.getValue();
            out.add(String.format(Locale.ROOT, "%s: %d runs, total %.2f ms, avg %.3f ms, max %.3f ms, %d errors (%d budget aborts)",
                    e.getKey(), s.runs, s.nanos / 1e6, s.runs == 0 ? 0 : s.nanos / 1e6 / s.runs, s.maxNanos / 1e6, s.errors, s.aborts));
        }
        return out;
    }
}
