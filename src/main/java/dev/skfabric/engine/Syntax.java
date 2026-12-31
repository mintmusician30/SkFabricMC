package dev.skfabric.engine;

import java.util.*;
import java.util.function.Predicate;
import java.util.concurrent.atomic.AtomicBoolean;

/** Pattern registries. First registered match wins, so register specific patterns before generic ones. */
public final class Syntax {
    public interface Eff { void run(Ctx c, Expr[] a); default void run(Ctx c, Expr[] a, String source) { run(c, a); } }
    public interface Cond { boolean test(Ctx c, Expr[] a); default boolean test(Ctx c, Expr[] a, String source) { return test(c, a); } }
    public interface Fac { Expr make(Expr[] a); default Expr make(Expr[] a, String source) { return make(a); } }
    @FunctionalInterface public interface FacDetailed { Expr make(Expr[] a, String source); }
    /** Register an expression whose factory can see the matched source text (needed when a pattern uses tags such as `:yaw|:pitch` or `1¦dead`). */
    public static Registration exprDetailed(String p, FacDetailed f) {
        Objects.requireNonNull(f);
        return expr(p, new Fac() { @Override public Expr make(Expr[] a) { return f.make(a, p); } @Override public Expr make(Expr[] a, String source) { return f.make(a, source); } });
    }
    /** Builds an event filter from the pattern's arguments; may return null for "no filter". */
    public interface Flt { Predicate<Ctx> make(Expr[] a); }

    /** Test/diagnostic hook: called with "E|", "C|" or "F|" plus the pattern source each time the parser accepts a registered pattern. Null in normal use. */
    public static volatile java.util.function.Consumer<String> trace;
    public record Hit<T>(Pat pat, T fn, String[] groups) {}
    private record Ent<T>(Pat pat, T fn) {}
    private record Evt(String name, Pat pat, Flt flt) {}

    /** A removable syntax registration. Extensions should retain and close this handle on unload. */
    public static final class Registration implements AutoCloseable {
        private final Runnable remove;
        private final AtomicBoolean closed = new AtomicBoolean();
        private Registration(Runnable remove) { this.remove = remove; }
        @Override public void close() { if (closed.compareAndSet(false, true)) remove.run(); }
        public boolean isClosed() { return closed.get(); }
    }
    public record EvHit(String name, Flt flt, Pat pat, String[] groups) {}

    private static final List<Ent<Eff>> EFF = new ArrayList<>();
    private static final List<Ent<Cond>> COND = new ArrayList<>();
    private static final List<Ent<Fac>> EXPR = new ArrayList<>();
    private static final List<Evt> EVT = new ArrayList<>();
    private static final List<String> CATALOG = new ArrayList<>();
    /** Records a parser-handled section/structure wording in the public pattern inventory. */
    public static void catalogOnly(String p) { CATALOG.add(p); }

    public static Registration effect(String p, Eff f) {
        Ent<Eff> entry = new Ent<>(new Pat(p), Objects.requireNonNull(f)); EFF.add(entry);
        return new Registration(() -> EFF.remove(entry));
    }
    /** Registers an exact wording for syntax inventory while parsing with a safer equivalent pattern. */
    public static Registration catalogEffect(String displayPattern, String matchPattern, EffDetailed f) {
        Objects.requireNonNull(f);
        Eff adapter = new Eff() {
            @Override public void run(Ctx c, Expr[] a) { f.run(c, a, displayPattern); }
            @Override public void run(Ctx c, Expr[] a, String source) { f.run(c, a, source); }
        };
        Ent<Eff> entry = new Ent<>(new Pat(displayPattern, matchPattern), adapter); EFF.add(entry);
        return new Registration(() -> EFF.remove(entry));
    }
    /** Register an effect handler that can inspect the matched source text (useful for branch alternatives). */
    public static Registration effectDetailed(String p, EffDetailed f) {
        Objects.requireNonNull(f);
        Eff adapter = new Eff() {
            @Override public void run(Ctx c, Expr[] a) { f.run(c, a, p); }
            @Override public void run(Ctx c, Expr[] a, String source) { f.run(c, a, source); }
        };
        return effect(p, adapter);
    }
    @FunctionalInterface public interface EffDetailed { void run(Ctx c, Expr[] a, String source); }
    public static Registration condDetailed(String p, CondDetailed f) {
        Objects.requireNonNull(f);
        Cond adapter = new Cond() {
            @Override public boolean test(Ctx c, Expr[] a) { return f.test(c, a, p); }
            @Override public boolean test(Ctx c, Expr[] a, String source) { return f.test(c, a, source); }
        };
        return cond(p, adapter);
    }
    @FunctionalInterface public interface CondDetailed { boolean test(Ctx c, Expr[] a, String source); }
    public static Registration cond(String p, Cond f) {
        Ent<Cond> entry = new Ent<>(new Pat(p), Objects.requireNonNull(f)); COND.add(entry);
        return new Registration(() -> COND.remove(entry));
    }
    public static Registration expr(String p, Fac f) {
        Ent<Fac> entry = new Ent<>(new Pat(p), Objects.requireNonNull(f)); EXPR.add(entry);
        return new Registration(() -> EXPR.remove(entry));
    }
    /**
     * Register `newPattern` with the same handler as the already-registered pattern whose source text is `existingSrc` (an alias for a behaviour that
     * exists under different wording). The alias sits directly after the original so precedence is unchanged. `invert` negates a condition handler
     * (used for the "isn't ..." form of an existing positive condition). Returns null when the target pattern is not registered.
     */
    public static Registration alias(String kind, String existingSrc, String newPattern, boolean invert) {
        switch (kind) {
            case "expression": {
                for (int i = 0; i < EXPR.size(); i++) if (EXPR.get(i).pat.src.equals(existingSrc)) { Ent<Fac> e = new Ent<>(new Pat(newPattern), EXPR.get(i).fn); EXPR.add(i + 1, e); return new Registration(() -> EXPR.remove(e)); }
                return null; }
            case "effect": case "section": case "structure": {
                for (int i = 0; i < EFF.size(); i++) if (EFF.get(i).pat.src.equals(existingSrc)) { Ent<Eff> e = new Ent<>(new Pat(newPattern), EFF.get(i).fn); EFF.add(i + 1, e); return new Registration(() -> EFF.remove(e)); }
                return null; }
            case "condition": {
                for (int i = 0; i < COND.size(); i++) if (COND.get(i).pat.src.equals(existingSrc)) {
                    Cond f = COND.get(i).fn;
                    Cond g = !invert ? f : new Cond() { @Override public boolean test(Ctx c, Expr[] a) { return !f.test(c, a); } @Override public boolean test(Ctx c, Expr[] a, String source) { return !f.test(c, a, source); } };
                    Ent<Cond> e = new Ent<>(new Pat(newPattern), g); COND.add(i + 1, e); return new Registration(() -> COND.remove(e)); }
                return null; }
            case "event": {
                for (int i = 0; i < EVT.size(); i++) if (EVT.get(i).pat().src.equals(existingSrc)) { Evt o = EVT.get(i); Evt e = new Evt(o.name(), new Pat(newPattern), o.flt()); EVT.add(i + 1, e); return new Registration(() -> EVT.remove(e)); }
                return null; }
            default: return null;
        }
    }
    public static Registration event(String name, String p, Flt f) {
        Evt entry = new Evt(Objects.requireNonNull(name), new Pat(p), f); EVT.add(entry);
        return new Registration(() -> EVT.remove(entry));
    }

    /** Register a complete extension bundle and unload all of its syntaxes together. */
    public static final class Extension implements AutoCloseable {
        private final List<Registration> registrations = new ArrayList<>();
        private boolean closed;
        public Extension effect(String pattern, Eff handler) { ensureOpen(); registrations.add(Syntax.effect(pattern, handler)); return this; }
        public Extension condition(String pattern, Cond handler) { ensureOpen(); registrations.add(Syntax.cond(pattern, handler)); return this; }
        public Extension expression(String pattern, Fac factory) { ensureOpen(); registrations.add(Syntax.expr(pattern, factory)); return this; }
        public Extension event(String name, String pattern, Flt filter) { ensureOpen(); registrations.add(Syntax.event(name, pattern, filter)); return this; }
        private void ensureOpen() { if (closed) throw new IllegalStateException("Syntax extension is closed"); }
        public int size() { return registrations.size(); }
        @Override public void close() { if (!closed) { closed = true; for (int i = registrations.size() - 1; i >= 0; i--) registrations.get(i).close(); registrations.clear(); } }
    }
    public static Extension extension() { return new Extension(); }

    public static Hit<Eff> matchEffect(String s) { return find(EFF, s, null); }
    public static Hit<Cond> matchCond(String s) { return find(COND, s, null); }
    public static List<Hit<Eff>> matchEffects(String s) { return findAll(EFF, s); }
    public static List<Hit<Cond>> matchConds(String s) { return findAll(COND, s); }
    private static <T> List<Hit<T>> findAll(List<Ent<T>> l, String s) {
        List<Hit<T>> out = new ArrayList<>();
        for (Ent<T> e : l) { String[] g = e.pat.match(s); if (g != null) out.add(new Hit<>(e.pat, e.fn, g)); }
        sortHits(out, s, ((Object) l) == EFF);
        return out;
    }
    public static Hit<Fac> matchExpr(String s, boolean conjOnly) { return find(EXPR, s, conjOnly); }
    public static List<Hit<Fac>> matchExprs(String s, boolean conjOnly) {
        List<Hit<Fac>> out = new ArrayList<>();
        for (Ent<Fac> e : EXPR) if (e.pat.conj == conjOnly) { String[] g = e.pat.match(s); if (g != null) out.add(new Hit<>(e.pat, e.fn, g)); }
        sortHits(out, s, false);
        String low = s.toLowerCase(Locale.ROOT);
        for (String key : new String[]{" where ", " firework "}) {
            if (!low.contains(key)) continue;
            String word = key.trim();
            List<Hit<Fac>> first = new ArrayList<>(), rest = new ArrayList<>();
            for (Hit<Fac> h : out) if (h.pat().src.toLowerCase(Locale.ROOT).contains(word)) first.add(h); else rest.add(h);
            first.addAll(rest); out = first;
        }
        return out;
    }
    /** Number of required literal letters in a pattern. More literal words means a more specific match. */
    private static String literalPatternText(String src) {
        // Types, regex wildcards and Skript tags (place:, 1:, :force) do not constrain the matched text.
        return src.replaceAll("%[^%]*%", " ").replaceAll("<[^> ]+>", " ").replaceAll("[0-9]+¦", " ").replaceAll("(?<![A-Za-z0-9])[A-Za-z0-9]+:", " ");
    }
    private static int typeWeight(String type) {
        type = type.replace("-", "").replace("~", "").replace("*", "");
        int best = 0;
        for (String alt : type.toLowerCase(Locale.ROOT).split("/")) {
            int w = switch (alt) {
                case "object", "objects" -> 0;
                case "string", "strings" -> 1;
                case "entity", "entities", "entitydata", "entitydatas" -> 2;
                case "livingentity", "livingentities" -> 4;
                case "player", "players" -> 5;
                case "offlineplayer", "offlineplayers" -> 6;
                default -> Math.min(alt.length(), 16);
            };
            if (w > best) best = w;
        }
        return best;
    }
    private static int typeScore(String src) {
        int score = 0, depth = 0;
        for (int i = 0; i < src.length(); i++) {
            char ch = src.charAt(i);
            if (ch == '[') depth++;
            else if (ch == ']' && depth > 0) depth--;
            else if (ch == '%') {
                int j = src.indexOf('%', i + 1);
                if (j < 0) break;
                if (depth == 0) score += typeWeight(src.substring(i + 1, j));
                i = j;
            }
        }
        return score;
    }
    private static int specSeq(String s, int[] pos, char close, boolean optional) {
        int total = 0;
        while (pos[0] < s.length()) {
            char ch = s.charAt(pos[0]);
            if (close != 0 && (ch == close || ch == '|')) break;
            if (close == 0 && ch == '|') break;
            if (ch == '[') { pos[0]++; total += specGroup(s, pos, ']', true); }
            else if (ch == '(') { pos[0]++; total += specGroup(s, pos, ')', optional); }
            else {
                if (Character.isLetter(ch)) total += optional ? 1 : 4;
                pos[0]++;
            }
        }
        return total;
    }
    /** Alternatives contribute their least-specific branch; optional content is discounted. */
    private static int specGroup(String s, int[] pos, char close, boolean optional) {
        int best = Integer.MAX_VALUE;
        while (pos[0] < s.length()) {
            int branch = specSeq(s, pos, close, optional);
            if (branch < best) best = branch;
            if (pos[0] < s.length() && s.charAt(pos[0]) == '|') { pos[0]++; continue; }
            break;
        }
        if (pos[0] < s.length() && s.charAt(pos[0]) == close) pos[0]++;
        return best == Integer.MAX_VALUE ? 0 : best;
    }
    public static int specificity(String src) {
        String s = literalPatternText(src);
        int[] pos = {0};
        int score = specSeq(s, pos, (char) 0, false);
        if (pos[0] < s.length()) score += specGroup(s, pos, (char) 0, false);
        return score + typeScore(src);
    }
    private static final Map<String, List<String>> WORD_CACHE = new java.util.concurrent.ConcurrentHashMap<>();
    private static List<String> literalWords(String src) {
        return WORD_CACHE.computeIfAbsent(src, k -> {
            // Distinct words only: an alternative like `(=|==|is equal to|are equal to|is|are)` repeats "is", and
            // duplicates must not make a broad pattern score higher than the specific one it ties with.
            java.util.LinkedHashSet<String> words = new java.util.LinkedHashSet<>();
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("[a-z]{2,}").matcher(literalPatternText(k).toLowerCase(Locale.ROOT));
            while (m.find()) words.add(m.group());
            return new ArrayList<>(words);
        });
    }
    /**
     * Dynamic specificity: literal words that actually occur in the matched text count most. This prevents a broad
     * pattern with many optional/alternative words (for example `all %itemtypes% in %inventories%`) from beating the
     * exact wording the script used (`all bound ids in "world"`).
     */
    private static int wordStart(String input, String word) {
        int from = 0;
        while (from <= input.length() - word.length()) {
            int i = input.indexOf(word, from);
            if (i < 0) return -1;
            boolean beforeWord = i == 0 || !Character.isLetter(input.charAt(i - 1));
            boolean afterWord = i + word.length() >= input.length() || !Character.isLetter(input.charAt(i + word.length()));
            if (beforeWord && (word.length() > 3 || afterWord)) return i;
            from = i + 1;
        }
        return -1;
    }
    public static int matchScore(Pat pat, String input) {
        String in = input.toLowerCase(Locale.ROOT);
        int matched = 0, posSum = 0;
        for (String word : literalWords(pat.src)) {
            int at = wordStart(in, word);
            if (at < 0) continue;
            matched += word.length();
            posSum += at;
        }
        // Literal words that occur earlier in the input indicate the pattern matches it at the right place. This
        // resolves ambiguous captures such as `%number% block east of ...` matching a leading `1 block above ...`.
        return matched * 100 - posSum * 5;
    }
    private static int evScore(EvHit h, String input) { return matchScore(h.pat(), input); }
    public static EvHit matchEvent(String s) {
        EvHit best = null; int bestScore = Integer.MIN_VALUE;
        for (Evt e : EVT) {
            String[] g = e.pat.match(s);
            if (g == null) continue;
            int sc = matchScore(e.pat, s);
            if (sc > bestScore) { best = new EvHit(e.name, e.flt, e.pat, g); bestScore = sc; }
        }
        return best;
    }
    /** Every event registration whose pattern matches, most specific first (stable registration order on a tie). */
    public static List<EvHit> matchEvents(String s) {
        List<EvHit> out = new ArrayList<>();
        for (Evt e : EVT) { String[] g = e.pat.match(s); if (g != null) out.add(new EvHit(e.name, e.flt, e.pat, g)); }
        out.sort((a, b) -> Integer.compare(evScore(b, s), evScore(a, s)));
        return out;
    }

    private static <T> void sortHits(List<Hit<T>> out, String input, boolean typeAware) {
        out.sort((a, b) -> {
            int sa = matchScore(a.pat(), input), sb = matchScore(b.pat(), input);
            if (sa != sb) return Integer.compare(sb, sa);
            // On a literal tie for effects, prefer the pattern with more specific slot types
            // (`remove %players% from %bossbars%` over the generic `remove %objects% from %objects%`).
            if (typeAware) return Integer.compare(typeScore(b.pat().src), typeScore(a.pat().src));
            return 0;
        });
    }
    private static <T> Hit<T> find(List<Ent<T>> l, String s, Boolean conjOnly) {
        // Direct matcher API keeps registration precedence (handlers with equal wording may deliberately be overridden).
        for (Ent<T> e : l) {
            if (conjOnly != null && e.pat.conj != conjOnly) continue;
            String[] g = e.pat.match(s);
            if (g != null) return new Hit<>(e.pat, e.fn, g);
        }
        return null;
    }


    /** Return close syntax-pattern candidates for parser diagnostics. */
    public static List<String> suggestions(String kind, String input, int limit) {
        List<String> patterns = new ArrayList<>();
        switch (kind.toLowerCase(Locale.ROOT)) {
            case "effect" -> EFF.forEach(e -> patterns.add(e.pat.src));
            case "event" -> EVT.forEach(e -> patterns.add(e.pat.src));
            case "condition" -> COND.forEach(e -> patterns.add(e.pat.src));
            case "expression" -> EXPR.forEach(e -> patterns.add(e.pat.src));
            default -> { return List.of(); }
        }
        String first = firstWord(input);
        if (first.isEmpty()) return List.of();
        return patterns.stream()
                .map(p -> Map.entry(p, distance(first, firstWord(p))))
                .filter(e -> e.getValue() <= 2)
                .sorted(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).thenComparing(Map.Entry::getKey))
                .limit(Math.max(1, limit)).map(Map.Entry::getKey).toList();
    }

    /** Auto-correct only a unique one-edit typo in the first literal word; otherwise leave source untouched. */
    public static String autoCorrect(String kind, String input) {
        String first = firstWord(input);
        if (first.isEmpty()) return input;
        List<String> patterns = new ArrayList<>();
        switch (kind.toLowerCase(Locale.ROOT)) {
            case "effect" -> EFF.forEach(e -> patterns.add(e.pat.src));
            case "event" -> EVT.forEach(e -> patterns.add(e.pat.src));
            default -> { return input; }
        }
        int best = Integer.MAX_VALUE; String replacement = null; boolean tied = false;
        for (String pattern : patterns) {
            String candidate = firstWord(pattern); int d = distance(first, candidate);
            if (d < best) { best = d; replacement = candidate; tied = false; }
            else if (d == best && !Objects.equals(candidate, replacement)) tied = true;
        }
        if (best != 1 || tied || replacement == null) return input;
        return replacement + input.substring(first.length());
    }

    private static String firstWord(String pattern) {
        int placeholder = pattern.indexOf('%');
        String literal = placeholder < 0 ? pattern : pattern.substring(0, placeholder);
        literal = literal.replace("[", " ").replace("]", " ").replace("(", " ").replace(")", " ").replace('|', ' ').trim();
        if (literal.isEmpty()) return "";
        return literal.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
    }

    private static int distance(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 99;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] swap = prev; prev = cur; cur = swap;
        }
        return prev[b.length()];
    }

    /** Source text of every registered pattern of a kind ("event", "effect", "condition" or "expression"), in registration order. Used by docs tooling and addons for introspection. */
    public static List<String> patterns(String kind) {
        List<String> out = new ArrayList<>();
        switch (kind.toLowerCase(Locale.ROOT)) {
            case "effect" -> { EFF.forEach(e -> out.add(e.pat.src)); out.addAll(CATALOG); }
            case "event" -> EVT.forEach(e -> out.add(e.pat.src));
            case "condition" -> COND.forEach(e -> out.add(e.pat.src));
            case "expression" -> EXPR.forEach(e -> out.add(e.pat.src));
            default -> { }
        }
        return out;
    }

    public static void clearAll() { EFF.clear(); COND.clear(); EXPR.clear(); EVT.clear(); CATALOG.clear(); }
    public static int count() { return EFF.size() + COND.size() + EXPR.size() + EVT.size(); }
    public static int[] counts() { return new int[]{EVT.size(), EFF.size(), COND.size(), EXPR.size()}; }
}
