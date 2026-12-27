package dev.skfabric.engine;

import java.util.*;
import java.util.function.Function;

/** A value-producing node. Everything is a list internally; single values are 1-element lists. */
public interface Expr {
    enum Mode { SET, ADD, REMOVE, DELETE }

    List<Object> all(Ctx c);

    default Object one(Ctx c) { List<Object> l = all(c); return l.isEmpty() ? null : l.get(0); }
    default boolean isList() { return false; }
    /** Index keys parallel to all(c) for keyed list variables, or null when the expression has no keys. */
    default List<String> keys(Ctx c) { return null; }
    default boolean changeable() { return false; }
    default void change(Ctx c, Mode m, List<Object> v) { throw new SkriptException("This can't be changed"); }

    static Expr constant(Object o) { List<Object> l = o == null ? List.of() : List.of(o); return c -> l; }
    static Expr fn(Function<Ctx, Object> f) { return c -> Types.list(f.apply(c)); }
}
