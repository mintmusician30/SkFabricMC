package dev.skfabric.engine;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Functions implemented in Java (by SkFabric addons) and callable from scripts as {@code name(args)}.
 * Unlike script functions these survive {@code /skript reload}; they are removed only when their registration is closed.
 * A script function with the same name wins, and both win over {@link Builtins}.
 */
public final class JavaFunctions {
    private JavaFunctions() {}

    /** Receives each argument as its own list (a single value is a one-element list) and returns the result list. */
    @FunctionalInterface public interface Fn { List<Object> call(List<List<Object>> args); }

    private record Entry(String name, String owner, Fn fn) {}
    private static final Map<String, Entry> FUNCS = new ConcurrentHashMap<>();

    /** @throws IllegalArgumentException if the name is blank, not an identifier, or already taken by another Java function. */
    public static AutoCloseable register(String name, String owner, Fn fn) {
        Objects.requireNonNull(fn, "fn");
        String key = key(name);
        if (!key.matches("[a-z_][a-z0-9_:.\\-]*")) throw new IllegalArgumentException("Invalid function name: '" + name + "'");
        Entry e = new Entry(key, owner == null ? "?" : owner, fn);
        if (FUNCS.putIfAbsent(key, e) != null)
            throw new IllegalArgumentException("Function '" + name + "' is already registered by " + FUNCS.get(key).owner());
        AtomicBoolean closed = new AtomicBoolean();
        return () -> { if (closed.compareAndSet(false, true)) FUNCS.remove(key, e); };
    }

    /** @return the result, or null when no Java function has that name. */
    public static List<Object> call(String name, List<List<Object>> args) {
        Entry e = FUNCS.get(key(name));
        if (e == null) return null;
        List<Object> r = e.fn().call(args);
        return r == null ? new ArrayList<>() : new ArrayList<>(r);
    }

    public static boolean exists(String name) { return FUNCS.containsKey(key(name)); }
    public static SortedSet<String> names() { return new TreeSet<>(FUNCS.keySet()); }
    public static String owner(String name) { Entry e = FUNCS.get(key(name)); return e == null ? null : e.owner(); }
    private static String key(String n) { return n == null ? "" : n.trim().toLowerCase(Locale.ROOT); }
}
