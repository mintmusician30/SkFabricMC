package dev.skfabric.engine;

import java.util.*;
import java.util.function.*;

/** Property registry for "X of Y" / "Y's X". Getters return null when the object doesn't have the property. */
public final class Props {
    public record Def(String name, Function<Object, Object> get, BiConsumer<Object, Object> set) {}
    private static final Map<String, Def> M = new HashMap<>();

    public static void def(String names, Function<Object, Object> get, BiConsumer<Object, Object> set) {
        String[] ns = names.split("\\|");
        Def d = new Def(ns[0], get, set);
        for (String n : ns) M.put(n.toLowerCase(Locale.ROOT), d);
    }
    private static final Set<String> PRIORITY = new HashSet<>();
    /**
     * Like {@link #def} but the parser tries these properties before the registered expression patterns. Use it for names that a catch-all
     * pattern would otherwise swallow (e.g. `world border size of x` matching `world %string%`). If the property yields nothing for the object,
     * the registered pattern is still evaluated as a fallback.
     */
    public static void defPriority(String names, Function<Object, Object> get, BiConsumer<Object, Object> set) {
        def(names, get, set);
        for (String n : names.split("\\|")) PRIORITY.add(n.trim().toLowerCase(Locale.ROOT));
    }
    public static boolean isPriority(String n) { return PRIORITY.contains(n.trim().toLowerCase(Locale.ROOT)); }
    public static Def find(String n) { return M.get(n.trim().toLowerCase(Locale.ROOT)); }
    public static void clear() { M.clear(); PRIORITY.clear(); }
}
