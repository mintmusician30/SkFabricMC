package dev.skfabric.engine;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Skript-style variables: flat map keyed "a::b::c", list = every key under "a::". Case-insensitive. */
public final class Vars {
    public static class MapStore {
        final Map<String, Object> m;
        public MapStore() { this(new LinkedHashMap<>()); }
        MapStore(Map<String, Object> m) { this.m = m; }

        public Object get(String k) { return m.get(k.toLowerCase(Locale.ROOT)); }
        public void set(String k, Object v) {
            k = k.toLowerCase(Locale.ROOT);
            if (v == null) m.remove(k); else m.put(k, v);
        }
        public List<String> keys(String prefix0) {
            final String prefix = prefix0.toLowerCase(Locale.ROOT);
            List<String> ks = new ArrayList<>();
            for (String k : m.keySet()) if (k.startsWith(prefix)) ks.add(k);
            ks.sort((a, b) -> cmp(a.substring(prefix.length()), b.substring(prefix.length())));
            return ks;
        }
        public List<Object> list(String prefix) {
            List<Object> out = new ArrayList<>();
            for (String k : keys(prefix)) out.add(m.get(k));
            return out;
        }
        public void clear(String prefix0) {
            final String prefix = prefix0.toLowerCase(Locale.ROOT);
            m.keySet().removeIf(k -> k.startsWith(prefix));
        }
        /** Next free 1-based index under prefix (prefix includes trailing "::"). */
        public int nextIndex(String prefix) {
            int max = 0;
            for (String k : keys(prefix)) {
                String rest = k.substring(prefix.length());
                int i = rest.indexOf("::");
                String first = i < 0 ? rest : rest.substring(0, i);
                try { max = Math.max(max, Integer.parseInt(first)); } catch (NumberFormatException ignored) {}
            }
            return max + 1;
        }
        static int cmp(String a, String b) {
            String[] x = a.split("::"), y = b.split("::");
            for (int i = 0; i < Math.min(x.length, y.length); i++) {
                int c;
                try { c = Long.compare(Long.parseLong(x[i]), Long.parseLong(y[i])); }
                catch (NumberFormatException e) { c = x[i].compareTo(y[i]); }
                if (c != 0) return c;
            }
            return Integer.compare(x.length, y.length);
        }
    }

    public static final MapStore GLOBAL = new MapStore(new ConcurrentHashMap<>());

    // ---- persistence ----
    public interface Codec { String tag(); String enc(Object o); Object dec(String s); }
    private static final List<Codec> CODECS = new ArrayList<>();
    public static void codec(Codec c) { CODECS.add(c); }

    /** Serialises all persistable globals to the file format. Cheap; call on the server thread. */
    public static synchronized String snapshot() {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(GLOBAL.m).entrySet()) {
            if (e.getKey().startsWith("-")) continue;          // {-temp} variables are never saved
            String enc = encode(e.getValue());
            if (enc != null) sb.append(esc(e.getKey())).append('\t').append(enc).append('\n');
            else Bus.error("Variable '" + e.getKey() + "' has a value type with no persistence codec; it was not saved", null);
        }
        return sb.toString();
    }

    /** Blocking save: snapshot + crash-safe write. */
    public static void save(Path file) throws IOException { write(file, snapshot()); }

    private static final java.util.concurrent.ExecutorService IO = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "skfabric-io"); t.setDaemon(true); return t;
    });

    /** Snapshots on the calling thread (so no live data is touched off-thread), writes on the IO thread. */
    public static java.util.concurrent.Future<?> saveAsync(Path file) {
        final String data = snapshot();
        return IO.submit(() -> {
            try { write(file, data); } catch (IOException e) { Bus.error("Couldn't save variables: " + e, e); }
        });
    }

    /** Waits for queued async writes (use on shutdown). */
    public static void flush() {
        try { IO.submit(() -> {}).get(10, java.util.concurrent.TimeUnit.SECONDS); }
        catch (Exception e) { Bus.error("Timed out flushing variable writes: " + e, e); }
    }

    /** tmp file + fsync + atomic rename; the previous good file is kept as "<name>.bak". */
    static synchronized void write(Path file, String data) throws IOException {
        Path dir = file.toAbsolutePath().getParent();
        if (dir != null) Files.createDirectories(dir);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (var ch = java.nio.channels.FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            ch.write(java.nio.ByteBuffer.wrap(data.getBytes(StandardCharsets.UTF_8)));
            ch.force(true);
        }
        if (Files.exists(file)) Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        try { Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
    }

    /**
     * Loads variables, skipping (and reporting) malformed or unknown entries instead of failing. If the main
     * file is missing but a ".bak" exists, the backup is loaded. Returns the number of skipped lines.
     */
    public static synchronized int load(Path file) throws IOException {
        Path src = file;
        if (!Files.exists(src)) {
            Path bak = file.resolveSibling(file.getFileName() + ".bak");
            if (!Files.exists(bak)) return 0;
            Bus.error("Variable file missing - restoring from " + bak.getFileName(), null);
            src = bak;
        }
        int skipped = 0, lineNo = 0;
        for (String line : Files.readAllLines(src, StandardCharsets.UTF_8)) {
            lineNo++;
            if (line.isEmpty()) continue;
            try {
                String[] p = line.split("\t", 3);
                if (p.length < 3) throw new IllegalArgumentException("expected key<TAB>type<TAB>value");
                Object v = decode(p[1], unesc(p[2]));
                if (v == null) throw new IllegalArgumentException("unknown or undecodable type '" + p[1] + "'");
                GLOBAL.m.put(unesc(p[0]), v);
            } catch (RuntimeException e) {
                skipped++;
                Bus.error(src.getFileName() + " line " + lineNo + ": skipped bad variable entry (" + e.getMessage() + ")", null);
            }
        }
        return skipped;
    }

    private static String encode(Object v) {
        if (v instanceof Number n) return "n\t" + n.doubleValue();
        if (v instanceof Boolean b) return "b\t" + b;
        if (v instanceof String s) return "s\t" + esc(s);
        if (v instanceof Types.Timespan t) return "t\t" + t.ticks();
        if (v instanceof List<?> list) {
            List<String> parts = new ArrayList<>(list.size());
            for (Object item : list) {
                String nested = encode(item);
                if (nested == null) return null; // never persist a partially-restorable list
                parts.add(Base64.getUrlEncoder().withoutPadding().encodeToString(nested.getBytes(StandardCharsets.UTF_8)));
            }
            return "l\t" + String.join(",", parts);
        }
        for (Codec c : CODECS) {
            try { String s = c.enc(v); if (s != null) return c.tag() + "\t" + esc(s); }
            catch (RuntimeException e) { Bus.error("Variable persistence codec '" + c.tag() + "' failed while saving " + v.getClass().getName() + ": " + e, e); }
        }
        return null;
    }
    private static Object decode(String tag, String val) {
        switch (tag) {
            case "n": return Double.parseDouble(val);
            case "b": return Boolean.parseBoolean(val);
            case "s": return val;
            case "t": return new Types.Timespan(Long.parseLong(val));
            case "l": {
                List<Object> out = new ArrayList<>();
                if (val.isEmpty()) return out;
                for (String part : val.split(",", -1)) {
                    String nested = new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8);
                    int tab = nested.indexOf('\t');
                    if (tab < 1) throw new IllegalArgumentException("bad nested list value");
                    Object item = decode(nested.substring(0, tab), nested.substring(tab + 1));
                    if (item == null) throw new IllegalArgumentException("unsupported nested list value");
                    out.add(item);
                }
                return out;
            }
            default:
                for (Codec c : CODECS) if (c.tag().equals(tag)) { try { return c.dec(val); } catch (RuntimeException ignored) {} }
                return null;
        }
    }
    private static String esc(String s) { return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n"); }
    private static String unesc(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
            } else sb.append(c);
        }
        return sb.toString();
    }
}
