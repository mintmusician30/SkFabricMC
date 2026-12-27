package dev.skfabric.engine;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/** Thread-safe extension registry for computed placeholders. Names are case-insensitive. */
public final class PlaceholderRegistry {
    private static final Map<String, Function<Ctx, ?>> VALUES = new ConcurrentHashMap<>();
    private PlaceholderRegistry() {}

    public static AutoCloseable register(String name, Function<Ctx, ?> resolver) {
        String key = normalize(name);
        Objects.requireNonNull(resolver, "resolver");
        Function<Ctx, ?> previous = VALUES.putIfAbsent(key, resolver);
        if (previous != null) throw new IllegalArgumentException("Placeholder already registered: " + key);
        AtomicBoolean closed = new AtomicBoolean();
        return () -> {
            if (closed.compareAndSet(false, true)) VALUES.remove(key, resolver);
        };
    }

    public static String resolve(String name, Ctx context) {
        Function<Ctx, ?> resolver = VALUES.get(normalize(name));
        if (resolver == null) return null;
        Object value = resolver.apply(context);
        return value == null ? "" : Types.str(value);
    }

    public static boolean contains(String name) { return VALUES.containsKey(normalize(name)); }
    public static int size() { return VALUES.size(); }

    private static String normalize(String name) {
        if (name == null) throw new IllegalArgumentException("Placeholder name cannot be null");
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty() || key.length() > 128 || !key.matches("[a-z0-9_.:-]+"))
            throw new IllegalArgumentException("Invalid placeholder name: " + name);
        return key;
    }
}
