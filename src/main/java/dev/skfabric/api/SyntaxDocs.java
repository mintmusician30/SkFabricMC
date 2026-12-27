package dev.skfabric.api;

import java.util.*;

/** Registry of documented syntax contributed by addons, used for docs export and the in-game listing. */
public final class SyntaxDocs {
    private SyntaxDocs() {}

    public record Entry(String addon, String kind, String pattern, Doc doc) {}
    private static final List<Entry> ENTRIES = new ArrayList<>();

    static synchronized AutoCloseable add(String addon, String kind, String pattern, Doc doc) {
        Entry e = new Entry(addon, kind, pattern, doc == null ? Doc.NONE : doc);
        ENTRIES.add(e);
        return () -> { synchronized (SyntaxDocs.class) { ENTRIES.remove(e); } };
    }

    public static synchronized List<Entry> entries() { return List.copyOf(ENTRIES); }
    public static synchronized List<Entry> entries(String addon) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : ENTRIES) if (e.addon().equalsIgnoreCase(addon)) out.add(e);
        return out;
    }

    /** Markdown reference of every documented addon syntax, grouped by addon then kind. */
    public static synchronized String markdown() {
        StringBuilder sb = new StringBuilder("# SkFabric addon syntax\n");
        Map<String, List<Entry>> byAddon = new TreeMap<>();
        for (Entry e : ENTRIES) byAddon.computeIfAbsent(e.addon(), k -> new ArrayList<>()).add(e);
        if (byAddon.isEmpty()) return sb.append("\nNo addon syntax is registered.\n").toString();
        for (var a : byAddon.entrySet()) {
            sb.append("\n## ").append(a.getKey()).append('\n');
            for (String kind : new String[]{"event", "effect", "condition", "expression"}) {
                List<Entry> list = a.getValue().stream().filter(e -> e.kind().equals(kind)).toList();
                if (list.isEmpty()) continue;
                sb.append("\n### ").append(Character.toUpperCase(kind.charAt(0))).append(kind.substring(1)).append("s\n");
                for (Entry e : list) {
                    sb.append("\n#### ").append(e.doc().name().isBlank() ? e.pattern() : e.doc().name()).append('\n');
                    sb.append("`").append(e.pattern()).append("`\n");
                    if (!e.doc().description().isBlank()) sb.append('\n').append(e.doc().description()).append('\n');
                    if (!e.doc().returns().isEmpty()) sb.append("\nReturns: ").append(String.join(", ", e.doc().returns())).append('\n');
                    if (!e.doc().since().isBlank()) sb.append("\nSince: ").append(e.doc().since()).append('\n');
                    for (String ex : e.doc().examples()) sb.append("\n```vb\n").append(ex).append("\n```\n");
                }
            }
        }
        return sb.toString();
    }
}
