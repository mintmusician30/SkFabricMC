package dev.skfabric.engine;

import java.util.*;

/**
 * Sections whose children are `key: value` entries (and nested `name:` sections), e.g.
 * <pre>
 * apply food component to player's tool:
 *     nutrition: 4
 *     saturation: 2.5
 * </pre>
 * Register a head pattern with {@link #register}; the handler receives the head's arguments and the parsed {@link Entries}. The same
 * pattern also works as a plain one-line effect (without the colon) with no entries, so scripts can rely on defaults.
 */
public final class EntrySections {
    private EntrySections() {}

    public interface Handler { void run(Ctx c, Expr[] args, Entries entries); }
    public interface DetailedHandler { void run(Ctx c, Expr[] args, Entries entries, String source); }

    /** A nested `head:` section with its own entries (for example "add text input:" inside a dialog). */
    public record Sub(String head, Entries entries) {}

    /** Parsed children of a section: keyed values (lower-case keys), flag-only lines, and nested sections in order. */
    public static final class Entries {
        private final Map<String, Expr> values = new LinkedHashMap<>();
        private final Set<String> flags = new LinkedHashSet<>();
        private final List<Sub> subs = new ArrayList<>();
        static final Entries EMPTY = new Entries();

        public boolean has(String key) { return values.containsKey(key.toLowerCase(Locale.ROOT)) || flags.contains(key.toLowerCase(Locale.ROOT)); }
        public Expr expr(String key) { return values.get(key.toLowerCase(Locale.ROOT)); }
        public List<Sub> subs() { return subs; }
        public Object one(String key, Ctx c) { Expr e = expr(key); return e == null ? null : e.one(c); }
        public List<Object> all(String key, Ctx c) { Expr e = expr(key); return e == null ? List.of() : e.all(c); }
        public String str(String key, Ctx c, String dflt) { Object o = one(key, c); return o == null ? dflt : Types.str(o); }
        public double num(String key, Ctx c, double dflt) { Object o = one(key, c); return o == null ? dflt : Types.toNum(o); }
        public boolean bool(String key, Ctx c, boolean dflt) {
            Object o = one(key, c); if (o == null) return flags.contains(key.toLowerCase(Locale.ROOT)) || dflt;
            return o instanceof Boolean b ? b : "true".equalsIgnoreCase(Types.str(o)) || "yes".equalsIgnoreCase(Types.str(o)) || "on".equalsIgnoreCase(Types.str(o));
        }
    }

    /** An entry set with nothing in it (defaults everywhere). */
    public static Entries empty() { return new Entries(); }

    private record Sec(Pat pat, Handler handler, DetailedHandler detailed) {}
    private static final List<Sec> ALL = new ArrayList<>();

    /** Registers the section (and the one-line effect form). */
    public static void register(String pattern, Handler handler) {
        ALL.add(new Sec(new Pat(pattern), handler, null));
        Syntax.effect(pattern, (c, a) -> handler.run(c, a, Entries.EMPTY));
    }
    /** Registers a section whose handler also sees the matched source text (needed for tag alternatives). */
    public static void registerDetailed(String pattern, DetailedHandler handler) {
        ALL.add(new Sec(new Pat(pattern), null, handler));
        Syntax.effectDetailed(pattern, (c, a, source) -> handler.run(c, a, Entries.EMPTY, source));
    }
    /** Registers an exact catalogued section wording with a safer matching pattern for parser arguments. */
    public static void registerCatalog(String displayPattern, String matchPattern, DetailedHandler handler) {
        ALL.add(new Sec(new Pat(displayPattern, matchPattern), null, handler));
        Syntax.catalogEffect(displayPattern, matchPattern, (c, a, source) -> handler.run(c, a, Entries.EMPTY, source));
    }
    /** Adds another wording for an existing section/eone-line effect, keeping the same handler. */
    public static void alias(String existingSrc, String newPattern) {
        for (Sec s : ALL) if (s.pat.src.equals(existingSrc)) {
            ALL.add(new Sec(new Pat(newPattern), s.handler, s.detailed));
            Syntax.alias("effect", existingSrc, newPattern, false);
            return;
        }
    }

    private static int colon(String s) {
        boolean q = false;
        for (int i = 0; i < s.length(); i++) { char ch = s.charAt(i); if (ch == '"') q = !q; else if (!q && ch == ':') return i; }
        return -1;
    }

    static Entries parse(Parser p, List<Parser.Node> kids) {
        Entries e = new Entries();
        for (Parser.Node k : kids) {
            String t = k.text().trim();
            if (t.endsWith(":") && (!k.kids().isEmpty() || colon(t) == t.length() - 1)) {
                e.subs.add(new Sub(t.substring(0, t.length() - 1).trim(), parse(p, k.kids())));
                continue;
            }
            int i = colon(t);
            if (i > 0 && i < t.length() - 1) e.values.put(t.substring(0, i).trim().toLowerCase(Locale.ROOT), p.expr(t.substring(i + 1).trim(), "object"));
            else e.flags.add(t.toLowerCase(Locale.ROOT));
        }
        return e;
    }

    static boolean section(Parser p, Parser.Node n, String body, List<Block.Stmt> out) {
        for (Sec s : ALL) {
            String[] g = s.pat.match(body);
            if (g == null) continue;
            Expr[] args = p.args(s.pat, g);
            Entries entries = parse(p, n.kids());
            out.add((c, next) -> { if (s.detailed != null) s.detailed.run(c, args, entries, body); else s.handler.run(c, args, entries); next.run(); });
            return true;
        }
        return false;
    }
}
