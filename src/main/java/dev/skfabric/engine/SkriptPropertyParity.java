package dev.skfabric.engine;

import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Skript property expressions for engine value types (strings, vectors, dates, numbers, timespans).
 * Each property answers both "X of Y" and "Y's X". Getters return null for other types so several
 * type-specific definitions can share one name (an earlier definition is consulted first).
 */
public final class SkriptPropertyParity {
    private SkriptPropertyParity() {}

    /** Registers a property, chaining to any earlier definition of the same name (first non-null wins). */
    public static void add(String names, Function<Object, Object> get, BiConsumer<Object, Object> set) {
        for (String name : names.split("\\|")) {
            Props.Def old = Props.find(name);
            Props.def(name, o -> { Object v = get.apply(o); return v != null || old == null ? v : old.get().apply(o); },
                    set == null && (old == null || old.set() == null) ? null
                            : (o, v) -> { if (set != null) set.accept(o, v); if (old != null && old.set() != null) old.set().accept(o, v); });
        }
    }

    private static Object n(double d) { return d; }

    public static void register() {
        add("length|lengths", o -> o instanceof String s ? n(s.codePointCount(0, s.length())) : o instanceof Types.Vector v ? n(v.length()) : null, null);
        add("squared length|squared lengths", o -> o instanceof Types.Vector v ? n(v.dot(v)) : null, null);
        add("unicode code point|character code point|unicode code position|character code position|code point|code position|unicode code|character code",
                o -> o instanceof String s && !s.isEmpty() ? n(s.codePointAt(0)) : null, null);
        add("unix timestamp", o -> o instanceof Types.Date d ? n(Math.floor(d.millis() / 1000.0)) : null, null);
        add("unix date", o -> o instanceof Number x ? new Types.Date((long) (x.doubleValue() * 1000.0)) : null, null);
    }
}
