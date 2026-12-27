package dev.skfabric.engine;

import java.util.*;
import java.util.function.Function;

/** Item/block aliases and SkBee tag aliases declared by scripts. */
public final class Aliases {
    private Aliases() {}

    @FunctionalInterface public interface TagExpander { List<String> expand(String tag); }

    private static final Map<String, Map<String, List<String>>> ITEM = new LinkedHashMap<>();
    private static final Map<String, Map<String, List<String>>> BLOCK = new LinkedHashMap<>();
    private static final Map<String, Map<String, List<String>>> ITEM_TAG = new LinkedHashMap<>();
    private static final Map<String, Map<String, List<String>>> BLOCK_TAG = new LinkedHashMap<>();
    private static final Deque<String> SCRIPT_STACK = new ArrayDeque<>();
    public static volatile TagExpander itemTagExpander, blockTagExpander;

    public static void clear() {
        ITEM.clear(); BLOCK.clear(); ITEM_TAG.clear(); BLOCK_TAG.clear(); SCRIPT_STACK.clear();
    }

    public static void beginScript(String script) {
        SCRIPT_STACK.push(script);
        ITEM.remove(script); BLOCK.remove(script); ITEM_TAG.remove(script); BLOCK_TAG.remove(script);
    }
    public static void endScript() { if (!SCRIPT_STACK.isEmpty()) SCRIPT_STACK.pop(); }
    private static String current() { return SCRIPT_STACK.isEmpty() ? "?" : SCRIPT_STACK.peek(); }

    /** Parses one `alias [=] values` entry. */
    public static void parseEntry(String key, String values, boolean block, boolean tag) {
        List<String> names = aliasNames(key);
        if (names.isEmpty()) return;
        List<String> targets = new ArrayList<>();
        for (String v : values.split(",")) { String t = v.trim(); if (!t.isEmpty()) targets.add(t); }
        if (targets.isEmpty()) return;
        String script = current();
        Map<String, Map<String, List<String>>> db = tag ? (block ? BLOCK_TAG : ITEM_TAG) : (block ? BLOCK : ITEM);
        Map<String, List<String>> byScript = db.computeIfAbsent(script, k -> new LinkedHashMap<>());
        for (String n : names) byScript.put(n, targets);
    }

    /** Expands `[any] name[s]` into the lookup spellings. */
    private static List<String> aliasNames(String raw) {
        String p = raw.trim().toLowerCase(Locale.ROOT);
        p = p.replaceFirst("^\\[?any\\]?\\s+", "");
        List<String> out = new ArrayList<>();
        for (String q : variants(p)) { q = q.trim(); if (!q.isEmpty() && !out.contains(q)) out.add(q); }
        return out;
    }
    private static List<String> variants(String p) {
        if (p.contains("[s]")) {
            String base = p.replace("[s]", "");
            return List.of(base.trim(), (base + "s").trim());
        }
        if (p.contains("[es]")) {
            String base = p.replace("[es]", "");
            return List.of(base.trim(), (base + "es").trim());
        }
        if (p.endsWith("s") && p.length() > 2) {
            String sing = p.substring(0, p.length() - 1);
            return List.of(sing, p);
        }
        return List.of(p, p + "s");
    }
    private static String cleanName(String raw) {
        String n = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        n = n.replaceFirst("^(?:an?|the|any)\\s+", "");
        return n;
    }
    private static boolean hasAlias(String name, boolean block, boolean tag) {
        Map<String, Map<String, List<String>>> db = tag ? (block ? BLOCK_TAG : ITEM_TAG) : (block ? BLOCK : ITEM);
        return find(db, name) != null;
    }
    private static List<String> find(Map<String, Map<String, List<String>>> db, String name) {
        String cur = current();
        if (cur != null) {
            Map<String, List<String>> l = db.get(cur);
            if (l != null && l.containsKey(name)) return l.get(name);
        }
        for (var e : db.entrySet()) {
            List<String> v = e.getValue().get(name);
            if (v != null) return v;
        }
        return null;
    }

    /** Returns whether an alias or tag alias exists for the given item/block kind. */
    public static boolean hasAlias(String raw, boolean block) {
        String n = cleanName(raw);
        return hasAlias(n, block, false) || hasAlias(n, block, true);
    }

    /** Expands an item alias to concrete item ids/names. Returns an empty list when the name is not an alias. */
    public static List<String> resolveItem(String raw) { return resolve(raw, false); }
    /** Expands a block alias to concrete block ids/names. Returns an empty list when the name is not an alias. */
    public static List<String> resolveBlock(String raw) { return resolve(raw, true); }

    private static List<String> resolve(String raw, boolean block) {
        String n = cleanName(raw);
        if (n.isEmpty()) return List.of();
        List<String> out = new ArrayList<>();
        resolveInto(n, block, out, new HashSet<>(), 0);
        return out;
    }
    private static void resolveInto(String name, boolean block, List<String> out, Set<String> seen, int depth) {
        if (depth > 8 || !seen.add((block ? "b:" : "i:") + name)) return;
        List<String> tag = find(block ? BLOCK_TAG : ITEM_TAG, name);
        if (tag != null) {
            TagExpander ex = block ? blockTagExpander : itemTagExpander;
            for (String t : tag) {
                String tid = t.startsWith("#") ? t.substring(1) : t;
                if (ex != null) {
                    List<String> expanded = ex.expand(tid);
                    if (expanded != null) out.addAll(expanded);
                } else out.add("#" + tid);
            }
            return;
        }
        List<String> target = find(block ? BLOCK : ITEM, name);
        if (target == null) return;
        for (String t : target) {
            String clean = cleanName(t);
            if (clean.startsWith("#")) {
                String tid = clean.substring(1);
                TagExpander ex = block ? blockTagExpander : itemTagExpander;
                if (ex != null) { List<String> expanded = ex.expand(tid); if (expanded != null) out.addAll(expanded); }
                else out.add(clean);
                continue;
            }
            if (hasAlias(clean, block, false) || hasAlias(clean, block, true)) resolveInto(clean, block, out, seen, depth + 1);
            else out.add(t);
        }
    }
}
