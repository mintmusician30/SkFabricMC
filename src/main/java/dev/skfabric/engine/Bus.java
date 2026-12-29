package dev.skfabric.engine;

import java.util.*;
import java.util.function.*;

/** Holds every loaded trigger/command/function and dispatches events to them. Server-thread only. */
public final class Bus {
    public static volatile int generation = 0;

    public static final class Trigger {
        public final String event, script;
        public Predicate<Ctx> filter;
        public Block body;
        public Trigger(String event, String script) { this.event = event; this.script = script; }
    }
    public record Timer(long period, Trigger t, Expr world) {}

    public static final class ArgSpec { public String type; public boolean optional; public String def; }
    public static final class SkCommand {
        public String name, permission, permMessage, usage, description, script, executableBy = "all";
        public List<String> aliases = new ArrayList<>();
        public List<ArgSpec> args = new ArrayList<>();
        public long cooldownTicks;
        public String cooldownMessage, cooldownBypass;
        public Block body;
    }

    private static final Map<String, List<Trigger>> T = new HashMap<>();
    private static final List<Timer> TIMERS = new ArrayList<>();
    public static final Map<String, SkCommand> COMMANDS = new LinkedHashMap<>();
    public static final Map<String, Func> FUNCS = new HashMap<>();
    public static final Map<String, Map<String, String>> META = new LinkedHashMap<>();   // script -> metadata keys
    private static long tick;

    public static BiConsumer<String, Throwable> errorSink = (m, e) -> { System.err.println(m); if (e != null) e.printStackTrace(); };
    public static void error(String m, Throwable e) { errorSink.accept(m, e); }

    public static void clear() {
        generation++;
        T.clear(); TIMERS.clear(); PumpkinBatch14.clear(); COMMANDS.clear(); FUNCS.clear(); Sched.clear(); META.clear(); Parser.resetLoaded();
    }
    /** Removes everything one script registered (triggers, timers, commands, functions, metadata). Returns how many items went. */
    public static int removeScript(String script) {
        int n = 0;
        for (var l : T.values()) { int b = l.size(); l.removeIf(t -> script.equals(t.script)); n += b - l.size(); }
        int b = TIMERS.size(); TIMERS.removeIf(t -> script.equals(t.t().script)); n += b - TIMERS.size();
        n += PumpkinBatch14.remove(script);
        b = COMMANDS.size(); COMMANDS.values().removeIf(c -> script.equals(c.script)); n += b - COMMANDS.size();
        b = FUNCS.size(); FUNCS.values().removeIf(f -> script.equals(f.script)); n += b - FUNCS.size();
        META.remove(script);
        Parser.forget(script);
        generation++;
        return n;
    }
    /** Script names that currently own at least one trigger, timer, command or function. */
    public static java.util.SortedSet<String> scripts() {
        java.util.TreeSet<String> out = new java.util.TreeSet<>();
        for (var l : T.values()) for (Trigger t : l) out.add(t.script);
        for (Timer t : TIMERS) out.add(t.t().script);
        for (SkCommand c : COMMANDS.values()) out.add(c.script);
        for (Func f : FUNCS.values()) out.add(f.script);
        out.addAll(META.keySet());
        return out;
    }

    /**
     * Validates script metadata dependencies after all files have been parsed. A script with a
     * missing dependency is unloaded; dependants are then checked again so failures cascade.
     * Dependency names are script paths (for example "lib/common.sk"), comma-separated in
     * `script: depends: ...`.
     */
    public static List<String> validateDependencies() {
        List<String> errors = new ArrayList<>();
        boolean changed;
        do {
            changed = false;
            Set<String> loaded = new HashSet<>(META.keySet());
            for (var entry : new ArrayList<>(META.entrySet())) {
                String script = entry.getKey();
                String raw = entry.getValue().getOrDefault("depends",
                        entry.getValue().getOrDefault("dependencies", "")).trim();
                if (raw.isEmpty()) continue;
                for (String dependency : raw.split(",")) {
                    String dep = dependency.trim().replace('\\', '/');
                    if (dep.isEmpty()) continue;
                    if (!loaded.contains(dep)) {
                        errors.add(script + ": required script '" + dep + "' is not loaded; this script was disabled");
                        removeScript(script);
                        changed = true;
                        break;
                    }
                }
                if (changed) break;
            }
        } while (changed);
        return errors;
    }

    public static void add(Trigger t) { T.computeIfAbsent(t.event, k -> new ArrayList<>()).add(t); }
    public static void addTimer(Timer t) { TIMERS.add(t); }
    public static boolean has(String ev) { List<Trigger> l = T.get(ev); return l != null && !l.isEmpty(); }
    /** True when a trigger for the bare command label has a matching filter (used to hide the unknown-command reply). */
    public static boolean anyCommandTriggerMatches(String command) {
        List<Trigger> l = T.get("command"); if (l == null) return false;
        Ctx c = new Ctx(); c.set("command", command.toLowerCase(Locale.ROOT));
        for (Trigger t : l) {
            try { if (t.filter == null || t.filter.test(c)) return true; } catch (RuntimeException ignored) { }
        }
        return false;
    }
    public static int triggerCount() { int n = 0; for (var l : T.values()) n += l.size(); return n + TIMERS.size(); }

    public static Ctx fire(String ev, Consumer<Ctx> fill) { return fire(ev, null, fill); }

    /** Runs all triggers for an event. The returned context carries `cancelled` and any edited event values. */
    public static Ctx fire(String ev, String onlyScript, Consumer<Ctx> fill) {
        Ctx base = new Ctx();
        fill.accept(base);
        List<Trigger> l = T.get(ev);
        if (l == null) return base;
        for (Trigger t : new ArrayList<>(l)) {
            if (onlyScript != null && !onlyScript.equals(t.script)) continue;
            Ctx c = new Ctx();
            c.ev.putAll(base.ev);
            c.script = t.script;
            c.cancelled = base.cancelled;   // lets `on cancelled <event>` see earlier triggers' cancellation
            run(t, c);
            base.cancelled |= c.cancelled;
            for (var e : c.ev.entrySet()) if (!e.getKey().startsWith("loop-")) base.ev.put(e.getKey(), e.getValue());
        }
        return base;
    }

    static void run(Trigger t, Ctx c) {
        final long t0 = System.nanoTime();
        try {
            Limits.run(() -> { if (t.filter == null || t.filter.test(c)) t.body.run(c, () -> {}); });
            Prof.record(t.script, System.nanoTime() - t0, null);
        } catch (Throwable e) {
            Prof.record(t.script, System.nanoTime() - t0, e);
            error("[" + t.script + "] " + e.getMessage(), e);
        }
    }

    /** Call once per server tick. */
    public static void tick() {
        tick++;
        Limits.newTick();
        Sched.pump();
        PumpkinBatch14.realClockTick();
        for (Timer tm : new ArrayList<>(TIMERS)) {
            if (tick % Math.max(1, tm.period) != 0) continue;
            if (tm.world == null) { Ctx c = new Ctx(); c.script = tm.t.script; run(tm.t, c); }
            else for (Object w : tm.world.all(new Ctx())) { Ctx c = new Ctx(); c.script = tm.t.script; c.set("world", w); run(tm.t, c); }
        }
    }

    // ---- commands ----
    public static SkCommand command(String label) { return COMMANDS.get(label.toLowerCase(Locale.ROOT)); }

    private record CommandToken(String value, int start, int end) {}

    /** Tokenizes command input while preserving quoted arguments and their spaces. Invalid quotes return null. */
    private static List<CommandToken> tokenizeCommandLine(String raw) {
        List<CommandToken> out = new ArrayList<>();
        int i = 0;
        while (i < raw.length()) {
            while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
            if (i >= raw.length()) break;
            int start = i;
            StringBuilder value = new StringBuilder();
            char quote = 0;
            while (i < raw.length()) {
                char ch = raw.charAt(i++);
                if (quote != 0) {
                    if (ch == '\\' && i < raw.length() && (raw.charAt(i) == quote || raw.charAt(i) == '\\')) value.append(raw.charAt(i++));
                    else if (ch == quote) quote = 0;
                    else value.append(ch);
                } else if (ch == '\'' || ch == '"') quote = ch;
                else if (Character.isWhitespace(ch)) break;
                else value.append(ch);
            }
            if (quote != 0) return null;
            out.add(new CommandToken(value.toString(), start, i));
        }
        return out;
    }

    /** Parses raw argument text against the command's spec. Supports quoted words and greedy text arguments. */
    public static List<Object> parseArgs(SkCommand cmd, String raw) {
        List<CommandToken> tokens = tokenizeCommandLine(raw);
        if (tokens == null) return null;
        List<Object> out = new ArrayList<>();
        int ti = 0;
        for (int ai = 0; ai < cmd.args.size(); ai++) {
            ArgSpec a = cmd.args.get(ai);
            String type = a.type.toLowerCase(Locale.ROOT);
            boolean rest = (type.equals("text") || type.equals("string")) && ai == cmd.args.size() - 1;
            if (ti >= tokens.size()) {
                if (a.def != null) { Object d = Types.resolve(type, a.def); out.add(d != null ? d : a.def); continue; }
                if (a.optional) { out.add(null); continue; }
                return null;
            }
            String word;
            if (rest) {
                // Keep the original spacing for a greedy text argument, but decode a single quoted value.
                String tail = raw.substring(tokens.get(ti).start()).trim();
                if (tokens.size() - ti == 1 && tail.length() >= 2 &&
                        ((tail.charAt(0) == '"' && tail.charAt(tail.length() - 1) == '"') ||
                         (tail.charAt(0) == '\'' && tail.charAt(tail.length() - 1) == '\''))) word = tokens.get(ti).value();
                else word = tail;
            } else word = tokens.get(ti).value();
            Object value = isText(a) ? word : Types.resolve(type, word);
            if (value == null) return null;
            ti = rest ? tokens.size() : ti + 1;
            out.add(value);
        }
        return ti < tokens.size() ? null : out;
    }
    private static boolean isText(ArgSpec a) { String t = a.type.toLowerCase(Locale.ROOT); return t.equals("text") || t.equals("string"); }

    public static Ctx execute(SkCommand cmd, List<Object> args, String raw, Consumer<Ctx> fill) {
        Ctx c = new Ctx();
        c.script = cmd.script;
        fill.accept(c);
        List<Object> nonNull = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            Object v = args.get(i);
            if (v != null) { c.ev.put("arg-" + (i + 1), v); c.ev.putIfAbsent("arg-" + cmd.args.get(i).type.toLowerCase(Locale.ROOT), v); nonNull.add(v); }
        }
        c.ev.put("arguments", raw.isBlank() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(raw.trim().split("\\s+"))));
        final long t0 = System.nanoTime();
        try { Limits.run(() -> cmd.body.run(c, () -> {})); Prof.record(cmd.script, System.nanoTime() - t0, null); } catch (Throwable e) { Prof.record(cmd.script, System.nanoTime() - t0, e); error("[" + cmd.script + "] /" + cmd.name + ": " + e.getMessage(), e); }
        return c;
    }
}
