package dev.skfabric.api;

import dev.skfabric.engine.*;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Public entry point for addon authors. Everything here is safe to call from the server thread; the
 * {@code dev.skfabric.api} package is the supported, versioned surface (see {@link #API_LEVEL}) while
 * {@code dev.skfabric.engine} and {@code dev.skfabric.mc} are internals that may change.
 */
public final class SkFabricAPI {
    private SkFabricAPI() {}

    /** Bumped on every breaking change to this package. Addons can compare it in {@code onSkFabricLoad}. */
    public static final int API_LEVEL = 1;
    public static final String API_VERSION = "1.0.0";

    // ------------------------------------------------------------------ addon lifecycle
    private static final Map<String, Entry> ADDONS = new LinkedHashMap<>();
    private record Entry(SkAddon addon, AddonContext ctx) {}

    /**
     * Loads an addon. SkFabric does this for every {@code skfabric:addon} entrypoint; call it yourself only to load
     * an addon that isn't a separate mod (e.g. in tests). A failing addon is unloaded again and never throws to the caller.
     *
     * @return true if the addon loaded; false if the id was already in use or {@code onSkFabricLoad} threw.
     */
    public static synchronized boolean loadAddon(String id, SkAddon addon) {
        Objects.requireNonNull(addon, "addon");
        if (id == null || !id.matches("[a-z0-9_\\-.]+")) { Bus.error("[skfabric] invalid addon id '" + id + "' (use lowercase letters, digits, _ - .)", null); return false; }
        if (ADDONS.containsKey(id)) { Bus.error("[skfabric] addon '" + id + "' is already loaded", null); return false; }
        AddonContext ctx = new AddonContext(id);
        try { addon.onSkFabricLoad(ctx); }
        catch (Throwable t) { Bus.error("[skfabric] addon '" + id + "' failed to load: " + t, t); ctx.close(); return false; }
        ADDONS.put(id, new Entry(addon, ctx));
        return true;
    }

    /** Unloads an addon and removes every syntax, function, type and placeholder it registered. */
    public static synchronized boolean unloadAddon(String id) {
        Entry e = ADDONS.remove(id);
        if (e == null) return false;
        try { e.addon().onSkFabricUnload(e.ctx()); } catch (Throwable t) { Bus.error("[skfabric] addon '" + id + "' threw while unloading: " + t, t); }
        e.ctx().close();
        return true;
    }

    /** Notifies addons that scripts finished (re)loading. */
    public static synchronized void notifyScriptsLoaded() {
        for (var en : new ArrayList<>(ADDONS.entrySet())) {
            try { en.getValue().addon().onScriptsLoaded(en.getValue().ctx()); }
            catch (Throwable t) { Bus.error("[skfabric] addon '" + en.getKey() + "' threw in onScriptsLoaded: " + t, t); }
        }
    }

    public static synchronized List<String> addons() { return List.copyOf(ADDONS.keySet()); }
    public static synchronized boolean isAddonLoaded(String id) { return ADDONS.containsKey(id); }
    public static synchronized int registrationCount(String id) { Entry e = ADDONS.get(id); return e == null ? 0 : e.ctx().registrationCount(); }

    // ------------------------------------------------------------------ events
    /** What scripts did to a fired event. */
    public record EventResult(boolean cancelled, Map<String, Object> values) {
        public Object get(String key) { return values.get(key); }
        public <T> T get(String key, Class<T> type) { Object o = values.get(key); return type.isInstance(o) ? type.cast(o) : null; }
    }

    /**
     * Fires an event registered with {@link AddonContext#event}. {@code eventName} is the qualified name
     * ({@code addonId:name}, i.e. {@link AddonContext#qualify}). Null values are skipped. Scripts may edit values
     * (for example {@code set event-damage to 5}); read them back from the result.
     */
    public static EventResult fire(String eventName, Map<String, ?> values) {
        Ctx done = Bus.fire(eventName, c -> { if (values != null) values.forEach(c::set); });
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : done.ev.entrySet()) if (!e.getKey().startsWith("loop-")) out.put(e.getKey(), e.getValue());
        return new EventResult(done.cancelled, Collections.unmodifiableMap(out));
    }
    public static EventResult fire(String eventName, Consumer<Ctx> fill) {
        Ctx done = Bus.fire(eventName, fill);
        Map<String, Object> out = new LinkedHashMap<>();
        for (var e : done.ev.entrySet()) if (!e.getKey().startsWith("loop-")) out.put(e.getKey(), e.getValue());
        return new EventResult(done.cancelled, Collections.unmodifiableMap(out));
    }
    /** True if at least one loaded script listens for the event; lets you skip building expensive event values. */
    public static boolean hasListeners(String eventName) { return Bus.has(eventName); }

    // ------------------------------------------------------------------ variables
    /** Reads a global variable by its script name without braces, e.g. {@code "kills::steve"} for {@code {kills::steve}}. */
    public static Object getVariable(String name) { return Vars.GLOBAL.get(name); }
    /** Reads every element of a list variable; pass the name of the list without {@code ::*} (e.g. {@code "kills"}). */
    public static List<Object> getList(String name) { return Vars.GLOBAL.list(name + "::"); }
    /** The element keys of a list variable, in Skript's order. */
    public static List<String> listKeys(String name) {
        String prefix = (name + "::").toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String k : Vars.GLOBAL.keys(prefix)) { String rest = k.substring(prefix.length()); int i = rest.indexOf("::"); String first = i < 0 ? rest : rest.substring(0, i); if (!out.contains(first)) out.add(first); }
        return out;
    }
    /** Sets (or with null deletes) a global variable. */
    public static void setVariable(String name, Object value) { Vars.GLOBAL.set(name, value); }
    /** Deletes a variable and, if it is a list, everything under it. */
    public static void deleteVariable(String name) { Vars.GLOBAL.set(name, null); Vars.GLOBAL.clear(name + "::"); }

    // ------------------------------------------------------------------ functions
    /**
     * Calls a script function, an addon Java function or a built-in by name.
     *
     * @return the returned values (possibly empty), or null if there is no function with that name.
     * @throws SkriptException if the function itself fails.
     */
    public static List<Object> callFunction(String name, Object... args) {
        List<List<Object>> av = new ArrayList<>();
        for (Object a : args) av.add(a instanceof Collection<?> col ? new ArrayList<>(col) : Types.list(a));
        String key = name.toLowerCase(Locale.ROOT);
        Func f = Bus.FUNCS.get(key);
        if (f != null) return f.call(av);
        List<Object> r = JavaFunctions.call(name, av);
        return r != null ? r : Builtins.call(name, av);
    }
    public static boolean functionExists(String name) {
        return Bus.FUNCS.containsKey(name.toLowerCase(Locale.ROOT)) || JavaFunctions.exists(name) || Builtins.exists(name);
    }

    // ------------------------------------------------------------------ introspection
    /** Every registered pattern of a kind: {@code "event"}, {@code "effect"}, {@code "condition"} or {@code "expression"}. */
    public static List<String> patterns(String kind) { return Syntax.patterns(kind); }
    /** Markdown reference of all documented addon syntax. */
    public static String docsMarkdown() { return SyntaxDocs.markdown(); }
}
