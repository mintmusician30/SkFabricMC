package dev.skfabric.api;

import dev.skfabric.engine.*;

import java.util.*;
import java.util.function.*;

/**
 * Everything an addon can register, scoped to that addon. Each method returns this context so calls chain.
 * All registrations are removed together by {@link #close()} (done by SkFabric when the addon unloads).
 * Handlers run on the server thread; exceptions they throw are reported as script errors tagged with the addon id.
 *
 * <p>Pattern syntax is the same as SkFabric's built-ins: {@code [optional]}, {@code (a|b)}, {@code %type%},
 * {@code %-type%} (may be omitted) and {@code %types%} (plural). First registered match wins, so register
 * specific patterns before broad ones.
 */
public final class AddonContext implements AutoCloseable {
    private final String id;
    private final List<AutoCloseable> registrations = new ArrayList<>();
    private final List<Runnable> closeHooks = new ArrayList<>();
    private boolean closed;

    AddonContext(String id) { this.id = id; }

    /** The addon id this context belongs to (the mod id by default). */
    public String id() { return id; }
    public boolean isClosed() { return closed; }
    public int registrationCount() { return registrations.size(); }

    private void open() { if (closed) throw new IllegalStateException("Addon '" + id + "' is unloaded"); }
    private AddonContext track(AutoCloseable c) { registrations.add(c); return this; }

    private RuntimeException wrap(RuntimeException e) {
        return e instanceof SkriptException ? e : new SkriptException("[" + id + "] " + e);
    }

    // ------------------------------------------------------------------ effects
    public AddonContext effect(String pattern, Consumer<Args> handler) { return effect(pattern, handler, Doc.NONE); }
    public AddonContext effect(String pattern, Consumer<Args> handler, Doc doc) {
        open(); Objects.requireNonNull(handler, "handler");
        track(Syntax.effect(pattern, (c, a) -> { try { handler.accept(new Args(c, a)); } catch (RuntimeException e) { throw wrap(e); } }));
        return track(SyntaxDocs.add(id, "effect", pattern, doc));
    }

    // ------------------------------------------------------------------ conditions
    public AddonContext condition(String pattern, Predicate<Args> test) { return condition(pattern, test, Doc.NONE); }
    public AddonContext condition(String pattern, Predicate<Args> test, Doc doc) {
        open(); Objects.requireNonNull(test, "test");
        track(Syntax.cond(pattern, (c, a) -> { try { return test.test(new Args(c, a)); } catch (RuntimeException e) { throw wrap(e); } }));
        return track(SyntaxDocs.add(id, "condition", pattern, doc));
    }

    // ------------------------------------------------------------------ expressions
    /** A single-valued expression. Return null for "no value". Use {@link #expressionList} for plural results. */
    public AddonContext expression(String pattern, Function<Args, Object> value) { return expression(pattern, value, Doc.NONE); }
    public AddonContext expression(String pattern, Function<Args, Object> value, Doc doc) {
        open(); Objects.requireNonNull(value, "value");
        track(Syntax.expr(pattern, a -> c -> {
            try { return Types.list(value.apply(new Args(c, a))); } catch (RuntimeException e) { throw wrap(e); }
        }));
        return track(SyntaxDocs.add(id, "expression", pattern, doc));
    }
    public AddonContext expressionList(String pattern, Function<Args, List<?>> values) { return expressionList(pattern, values, Doc.NONE); }
    public AddonContext expressionList(String pattern, Function<Args, List<?>> values, Doc doc) {
        open(); Objects.requireNonNull(values, "values");
        track(Syntax.expr(pattern, a -> new Expr() {
            @Override public List<Object> all(Ctx c) {
                try { List<?> r = values.apply(new Args(c, a)); return r == null ? new ArrayList<>() : new ArrayList<>(r); }
                catch (RuntimeException e) { throw wrap(e); }
            }
            @Override public boolean isList() { return true; }
        }));
        return track(SyntaxDocs.add(id, "expression", pattern, doc));
    }

    // ------------------------------------------------------------------ events
    /**
     * Registers an event that scripts can listen for with {@code on <pattern>:}. Raise it from Java with
     * {@link SkFabricAPI#fire(String, Map)} using the same {@code eventName}; the values you pass become
     * {@code event-<key>} in the script.
     */
    public AddonContext event(String eventName, String pattern) { return event(eventName, pattern, Doc.NONE); }
    public AddonContext event(String eventName, String pattern, Doc doc) {
        open();
        track(Syntax.event(qualify(eventName), pattern, null));
        return track(SyntaxDocs.add(id, "event", pattern, doc));
    }
    /** Like {@link #event(String, String)} but the pattern may contain placeholders; {@code filter} decides per firing whether a trigger runs. */
    public AddonContext eventFiltered(String eventName, String pattern, Predicate<Args> filter, Doc doc) {
        open(); Objects.requireNonNull(filter, "filter");
        track(Syntax.event(qualify(eventName), pattern, a -> c -> filter.test(new Args(c, a))));
        return track(SyntaxDocs.add(id, "event", pattern, doc));
    }
    /** The internal name {@link SkFabricAPI#fire} must be given for an event registered by this addon. */
    public String qualify(String eventName) { return id + ":" + eventName; }
    /** Fires one of this addon's events. */
    public SkFabricAPI.EventResult fire(String eventName, Map<String, ?> values) { return SkFabricAPI.fire(qualify(eventName), values); }

    // ------------------------------------------------------------------ functions
    /** A Java function callable from scripts as {@code name(args)}; survives script reloads. */
    public AddonContext function(String name, JavaFunctions.Fn fn) { return function(name, fn, Doc.NONE); }
    public AddonContext function(String name, JavaFunctions.Fn fn, Doc doc) {
        open();
        JavaFunctions.Fn safe = a -> { try { return fn.call(a); } catch (RuntimeException e) { throw wrap(e); } };
        track(JavaFunctions.register(name, id, safe));
        return track(SyntaxDocs.add(id, "function", name + "(...)", doc));
    }

    // ------------------------------------------------------------------ types and placeholders
    /**
     * A new literal type. {@code parser} turns script text such as {@code ruby} into a value (or returns null when the
     * text isn't this type); {@code display} turns a value back into text and must return null for values it doesn't own.
     */
    public AddonContext type(String names, Function<String, Object> parser, Function<Object, String> display) {
        open(); Objects.requireNonNull(parser, "parser");
        track(Types.resolver(names, parser));
        if (display != null) track(Types.stringifier(display));
        return track(SyntaxDocs.add(id, "expression", names + " (type)", Doc.NONE));
    }
    /** A computed placeholder, usable as {@code %name%} style placeholders and in {@code placeholder} expressions. Keep it fast. */
    public AddonContext placeholder(String name, Function<Ctx, ?> resolver) {
        open();
        return track(PlaceholderRegistry.register(name, resolver));
    }

    /** Runs when the addon unloads, after its registrations are closed. */
    public AddonContext onClose(Runnable r) { open(); closeHooks.add(Objects.requireNonNull(r)); return this; }

    @Override public void close() {
        if (closed) return;
        closed = true;
        for (int i = registrations.size() - 1; i >= 0; i--) { try { registrations.get(i).close(); } catch (Exception ignored) {} }
        registrations.clear();
        for (Runnable r : closeHooks) { try { r.run(); } catch (RuntimeException ignored) {} }
        closeHooks.clear();
    }
}
