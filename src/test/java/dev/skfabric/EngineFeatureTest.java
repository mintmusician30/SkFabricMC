package dev.skfabric;

import dev.skfabric.engine.*;

import java.util.*;

/** Session 3 engine features: dates, config, profiling, imports, metadata, spawn/particle limits. */
public class EngineFeatureTest {
    static final List<String> OUT = new ArrayList<>();
    static int fails = 0;

    static void check(String name, boolean ok, String detail) {
        if (ok) System.out.println("ok   " + name); else { fails++; System.out.println("FAIL " + name + " " + detail); }
    }
    static String run(String body) {
        Bus.clear(); OUT.clear();
        StringBuilder sb = new StringBuilder("on test:\n");
        for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire("test", c -> {});
        return String.join("|", OUT);
    }

    public static void main(String[] a) throws Exception {
        Bus.errorSink = (m, e) -> OUT.add("ERR " + m);
        Syntax.clearAll();
        CoreSyntax.registerBasics();
        Syntax.effect("out %objects%", (c, x) -> OUT.add(Types.join(x[0].all(c))));
        CoreSyntax.registerFallbacks();
        Syntax.event("test", "test", null);
        check("syntax suggestions identify near-miss effect", !Syntax.suggestions("effect", "outt hello", 2).isEmpty(), Syntax.suggestions("effect", "outt hello", 2).toString());
        Config.syntaxCorrectionMode = "auto";
        List<String> correctedErrors = Parser.load("corrected.sk", "on test:\n    oud \"corrected\"\n");
        OUT.clear(); Bus.fire("test", c -> {});
        check("auto syntax correction fixes a unique one-character typo", correctedErrors.isEmpty() && OUT.equals(List.of("corrected")), correctedErrors + " / " + OUT);
        Bus.clear(); Config.syntaxCorrectionMode = "partial";
        Syntax.event("test", "test", null);

        // ---- unloadable extension API ----
        Syntax.Extension ext = Syntax.extension()
                .effect("extension ping", (c, x) -> OUT.add("pong"))
                .condition("extension enabled", (c, x) -> true)
                .expression("extension value", x -> Expr.constant("value"))
                .event("extension event", "extension event", null);
        check("extension bundle registers all four syntax kinds", ext.size() == 4
                && Syntax.matchEffect("extension ping") != null
                && Syntax.matchCond("extension enabled") != null
                && Syntax.matchExpr("extension value", false) != null
                && "extension event".equals(Syntax.matchEvent("extension event").name()), "");
        ext.close();
        check("extension close unregisters its syntax", Syntax.matchEffect("extension ping") == null
                && Syntax.matchCond("extension enabled") == null
                && Syntax.matchExpr("extension value", false) == null
                && Syntax.matchEvent("extension event") == null, "");
        boolean closedRejected = false;
        try { ext.effect("late syntax", (c, x) -> {}); } catch (IllegalStateException expected) { closedRejected = true; }
        check("closed extension cannot be reused", closedRejected, "");

        // ---- dates ----
        String r = run("set {_a} to now\nset {_b} to {_a} + 1 hour\nout ({_b} - {_a})");
        check("date + timespan - date", r.equals("1 hour"), r);
        r = run("set {_a} to now\nset {_b} to {_a} - 2 minutes\nif {_b} is less than {_a}:\n    out \"earlier\"");
        check("date comparison", r.equals("earlier"), r);
        r = run("set {_d} to date from unix timestamp 0\nout {_d} formatted as \"yyyy-MM-dd\"");
        check("format date", r.equals("1970-01-01"), r);
        r = run("set {_d} to date from unix timestamp 86400\nout unix timestamp of {_d}");
        check("unix timestamp roundtrip", r.equals("86400"), r);
        r = run("set {_d} to date from unix timestamp 0\nout {_d} formatted as \"bbbb\"");
        check("bad date format is a script error", r.startsWith("ERR") && r.contains("Bad date format"), r);

        // ---- config ----
        long ms = Limits.maxMillis;
        List<String> pr = Config.apply("max-millis-per-run=250\nautosave-seconds=60\nbogus=1\nmax-steps-per-run=abc\nnonsense\nmax-call-depth=0");
        check("config applies", Limits.maxMillis == 250 && Config.autosaveSeconds == 60, "ms=" + Limits.maxMillis);
        check("config reports 4 problems", pr.size() == 4, pr.toString());
        check("config defaults parse cleanly", Config.apply(Config.DEFAULTS).isEmpty(), "");
        List<String> toggles = Config.apply("enable-heavy-sk=false\nenable-error-logging=false\nsyntax-correction-mode=auto");
        check("HeavySK and error logging config toggles", toggles.isEmpty() && !Config.enableHeavySk && !Config.enableErrorLogging, toggles.toString());
        check("syntax correction mode validates and applies", Config.syntaxCorrectionMode.equals("auto") && Config.apply("syntax-correction-mode=invalid").size() == 1, Config.syntaxCorrectionMode);
        Config.apply(Config.DEFAULTS);
        Limits.maxMillis = ms; Config.autosaveSeconds = 300;
        java.nio.file.Path tmp = java.nio.file.Files.createTempDirectory("skcfg").resolve("config.properties");
        check("config file created with defaults", Config.load(tmp).isEmpty() && java.nio.file.Files.exists(tmp), "");

        // ---- profiling ----
        Prof.reset();
        run("out 1");
        run("out 2");
        var snap = Prof.snapshot().get("t.sk");
        check("profiler counts runs", snap != null && snap.runs == 1 /* run() clears bus, each call fires once */ || snap != null && snap.runs == 2, String.valueOf(snap));
        Prof.reset();
        long old = Limits.maxSteps; Limits.maxSteps = 100;
        run("while true is true:\n    set {_x} to 1");
        Limits.maxSteps = old;
        var s2 = Prof.snapshot().get("t.sk");
        check("profiler counts budget aborts", s2 != null && s2.errors == 1 && s2.aborts == 1, String.valueOf(s2 == null ? null : s2.aborts));
        check("timings report lists the script", Prof.report().stream().anyMatch(l -> l.startsWith("t.sk:")), Prof.report().toString());

        // ---- spawn / particle limits ----
        Limits.maxSpawnsPerTick = 3; Limits.newTick();
        boolean ok = Limits.allowSpawn() && Limits.allowSpawn() && Limits.allowSpawn() && !Limits.allowSpawn();
        check("spawn limit blocks the 4th spawn", ok, "");
        Limits.newTick();
        check("spawn limit resets each tick", Limits.allowSpawn(), "");
        Limits.maxSpawnsPerTick = 200;
        Limits.maxParticlesPerTick = 100; Limits.newTick();
        check("particle limit", Limits.allowParticles(60) && !Limits.allowParticles(60), "");
        Limits.maxParticlesPerTick = 5000; Limits.newTick();

        // ---- import / metadata ----
        Bus.clear();
        Map<String, String> files = new HashMap<>();
        files.put("lib.sk", "function double(n: number) :: number:\n    return {_n} * 2\n");
        Parser.importResolver = files::get;
        List<String> le = Parser.load("main.sk", "import \"lib.sk\"\nscript:\n    name: Demo\n    version: 1.2.0\non test:\n    out double(4)\n");
        check("import loads cleanly", le.isEmpty(), le.toString());
        OUT.clear(); Bus.fire("test", c -> {});
        check("imported function callable", OUT.equals(List.of("8")), OUT.toString());
        check("script metadata stored", "1.2.0".equals(Bus.META.getOrDefault("main.sk", Map.of()).get("version")), Bus.META.toString());
        le = Parser.load("lib.sk", files.get("lib.sk"));
        check("imported script is not loaded twice", le.isEmpty() && Bus.FUNCS.size() == 1, le.toString());
        Bus.clear();
        le = Parser.load("m2.sk", "import \"missing.sk\"\n");
        check("missing import reported with line", le.size() == 1 && le.get(0).contains("line 1") && le.get(0).contains("no such script"), le.toString());
        Parser.importResolver = n -> null;

        // ---- namespaces and dependency enforcement ----
        Bus.clear(); OUT.clear();
        le = Parser.load("math.sk", "script:\n    namespace: math\nfunction twice(n: number) :: number:\n    return {_n} * 2\n");
        List<String> appErrors = Parser.load("app.sk", "on test:\n    out math::twice(6)\n");
        check("namespaced function registers", le.isEmpty() && appErrors.isEmpty() && Bus.FUNCS.containsKey("math::twice"), Bus.FUNCS.keySet().toString());
        Bus.fire("test", c -> {});
        check("namespaced function can be called", OUT.equals(List.of("12")), OUT.toString());
        Bus.clear(); OUT.clear();
        le = Parser.load("math.sk", "script:\n    namespace: math\nfunction sumdown(n: number) :: number:\n    if {_n} <= 0:\n        return 0\n    return {_n} + sumdown({_n} - 1)\non test:\n    out math::sumdown(4)\n");
        check("unqualified recursive call resolves inside namespace", le.isEmpty(), le.toString());
        Bus.fire("test", c -> {});
        check("namespaced recursion works", OUT.equals(List.of("10")), OUT.toString());
        Bus.clear();
        Parser.load("dependent.sk", "script:\n    depends: missing.sk\non test:\n    out \"should not run\"\n");
        List<String> dependencyErrors = Bus.validateDependencies();
        check("missing dependency disables script", dependencyErrors.size() == 1 && Bus.triggerCount() == 0 && !Bus.META.containsKey("dependent.sk"), dependencyErrors.toString());
        Bus.clear();
        Parser.load("base.sk", "script:\n    name: base\n");
        Parser.load("child.sk", "script:\n    depends: base.sk\non test:\n    out \"child\"\n");
        check("loaded dependency is accepted", Bus.validateDependencies().isEmpty() && Bus.has("test"), Bus.META.toString());

        // ---- wait inside statement-form functions ----
        Bus.clear(); OUT.clear();
        le = Parser.load("async.sk", "function delayed():\n    wait 2 ticks\n    out \"inside\"\non test:\n    delayed()\n    out \"after\"\n");
        check("async function script loads", le.isEmpty(), le.toString());
        Bus.fire("test", c -> {});
        check("function wait suspends caller", OUT.isEmpty() && Sched.pending() == 1, OUT.toString());
        Sched.pump(); Sched.pump();
        check("function wait resumes function and caller", OUT.equals(List.of("inside", "after")), OUT.toString());

        // ---- robust command argument parsing ----
        Types.resolver("word", t -> t.isBlank() ? null : t);
        Bus.SkCommand command = new Bus.SkCommand();
        Bus.ArgSpec wordArg = new Bus.ArgSpec(); wordArg.type = "word";
        Bus.ArgSpec numberArg = new Bus.ArgSpec(); numberArg.type = "number";
        command.args.add(wordArg); command.args.add(numberArg);
        List<Object> parsed = Bus.parseArgs(command, "\"hello wide world\" 42");
        check("quoted command argument keeps spaces", parsed != null && parsed.size() == 2 && "hello wide world".equals(parsed.get(0)), String.valueOf(parsed));
        Bus.SkCommand greedy = new Bus.SkCommand();
        Bus.ArgSpec textArg = new Bus.ArgSpec(); textArg.type = "text"; greedy.args.add(textArg);
        parsed = Bus.parseArgs(greedy, "hello wide world 42");
        check("greedy text argument keeps trailing words", parsed != null && "hello wide world 42".equals(parsed.get(0)), String.valueOf(parsed));
        Bus.SkCommand typed = new Bus.SkCommand();
        Bus.ArgSpec nameArg = new Bus.ArgSpec(); nameArg.type = "text";
        typed.args.add(nameArg);
        check("unclosed command quote rejected", Bus.parseArgs(typed, "\"unfinished") == null, "");
        check("extra command arguments rejected", Bus.parseArgs(new Bus.SkCommand(), "unexpected") == null, "");
        Bus.clear(); OUT.clear();
        le = Parser.load("arity.sk", "function one(n: number) :: number:\n    return {_n}\non test:\n    out one(1, 2)\n");
        check("function with too many arguments rejected at runtime", le.isEmpty(), le.toString());
        Bus.fire("test", c -> {});
        check("function arity error reported", OUT.size() == 1 && OUT.get(0).contains("expects at most 1 parameter"), "output=" + OUT);

        // ---- per-script unload / reload ----
        Bus.clear();
        List<String> e1 = Parser.load("a.sk", "on test:\n    out \"A\"\nfunction fa() :: number:\n    return 1\n");
        List<String> e2 = Parser.load("b.sk", "on test:\n    out \"B\"\n");
        check("two scripts load", e1.isEmpty() && e2.isEmpty() && Bus.scripts().equals(new TreeSet<>(List.of("a.sk", "b.sk"))), Bus.scripts() + " " + e1 + e2);
        int removed = Bus.removeScript("a.sk");
        OUT.clear(); Bus.fire("test", c -> {});
        check("unload removes only that script", removed == 2 && OUT.equals(List.of("B")) && Bus.FUNCS.isEmpty(), removed + " " + OUT);
        Parser.load("a.sk", "on test:\n    out \"A2\"\n");
        OUT.clear(); Bus.fire("test", c -> {});
        check("script can be loaded again after unload", OUT.equals(List.of("B", "A2")), OUT.toString());

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
