package dev.skfabric;

import dev.skfabric.engine.*;

import java.nio.file.*;
import java.util.*;

/** Plain-main test for execution budgets, recursion limits, scheduler isolation and persistence. No Minecraft needed. */
public class EngineSafetyTest {
    static int fails = 0;
    static final List<String> ERRS = new ArrayList<>();
    static final List<String> OUT = new ArrayList<>();

    static void ok(String what, boolean cond) {
        if (!cond) { fails++; System.out.println("FAIL " + what); } else System.out.println("ok   " + what);
    }

    static void fresh() {
        Bus.clear(); ERRS.clear(); OUT.clear();
        Limits.maxSteps = 2_000_000L; Limits.maxMillis = 1_000L; Limits.maxCallDepth = 128; Limits.maxPendingTasks = 20_000;
    }

    static void load(String src) {
        List<String> errs = Parser.load("t.sk", src);
        if (!errs.isEmpty()) throw new AssertionError("script failed to load: " + errs);
    }

    public static void main(String[] args) throws Exception {
        Bus.errorSink = (m, e) -> ERRS.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        // 1. nested loops: each loop is individually finite, but the product is huge -> must hit the step budget
        fresh();
        Limits.maxSteps = 100_000;
        load("on test:\n    loop 1000 times:\n        loop 1000 times:\n            loop 1000 times:\n                set {_x} to 1\n");
        long t0 = System.nanoTime();
        Bus.fire("test", c -> {});
        ok("nested loops aborted by step budget", ERRS.size() == 1 && ERRS.get(0).contains("execution budget"));
        ok("budget abort is fast (<2s)", (System.nanoTime() - t0) < 2_000_000_000L);

        // 2. budget is per-run: a normal script still works right afterwards, and counters reset
        ERRS.clear(); Bus.clear(); Limits.maxSteps = 100_000;
        load("on test:\n    loop 10 times:\n        add 1 to {_n}\n    out \"done\"\n");
        Bus.fire("test", c -> {}); Bus.fire("test", c -> {});
        ok("budget resets between runs", ERRS.isEmpty() && OUT.equals(List.of("done", "done")));

        // 3. runaway recursion -> depth limit, not StackOverflowError
        fresh();
        load("function boom(n: number) :: number:\n    return boom({_n} + 1)\n\non test:\n    out boom(1)\n");
        Bus.fire("test", c -> {});
        ok("runaway recursion caught by depth limit", ERRS.size() == 1 && ERRS.get(0).contains("call depth"));

        // 4. legitimate recursion below the limit still works
        fresh();
        load("function fact(n: number) :: number:\n    if {_n} <= 1:\n        return 1\n    return {_n} * fact({_n} - 1)\n\non test:\n    out fact(20)\n");
        Bus.fire("test", c -> {});
        ok("recursion depth 20 ok", ERRS.isEmpty() && OUT.size() == 1);

        // 5. infinite while loop
        fresh();
        load("on test:\n    while true is true:\n        add 1 to {_n}\n");
        Bus.fire("test", c -> {});
        ok("infinite while aborted", ERRS.size() == 1 && ERRS.get(0).contains("without a wait"));

        // 6. depth counter doesn't leak after an abort (next run must not inherit a nonzero depth)
        fresh();
        load("function boom(n: number) :: number:\n    return boom({_n} + 1)\n\non test:\n    out boom(1)\n");
        for (int i = 0; i < 5; i++) Bus.fire("test", c -> {});
        ok("call depth doesn't leak across 5 aborted runs", ERRS.size() == 5 && ERRS.stream().allMatch(e -> e.contains("call depth")));

        // 7. scheduler: one failing task doesn't starve later tasks
        fresh();
        Sched.later(1, () -> { throw new RuntimeException("boom"); });
        Sched.later(1, () -> OUT.add("second ran"));
        Sched.pump();
        ok("failing task isolated", OUT.equals(List.of("second ran")) && ERRS.size() == 1 && ERRS.get(0).contains("boom"));

        // 8. pending-task cap
        fresh();
        Limits.maxPendingTasks = 50;
        boolean threw = false;
        try { for (int i = 0; i < 100; i++) Sched.later(1000, () -> {}); } catch (SkriptException e) { threw = true; }
        ok("pending task cap enforced", threw && Sched.pending() == 50);
        Bus.clear();
        ok("reload clears pending tasks", Sched.pending() == 0);

        // 9. wait inside a trigger resumes under a fresh budget and is dropped after reload
        fresh();
        load("on test:\n    wait 2 ticks\n    out \"after wait\"\n");
        Bus.fire("test", c -> {});
        Sched.pump(); Sched.pump(); Sched.pump();
        ok("wait resumes", OUT.equals(List.of("after wait")));

        // 10. persistence round trip + atomic write + backup
        Path dir = Files.createTempDirectory("skvars");
        Path f = dir.resolve("vars.sk");
        Vars.GLOBAL.set("a", 5.0); Vars.GLOBAL.set("s::1", "hello\tworld\nline2"); Vars.GLOBAL.set("flag", true);
        Vars.GLOBAL.set("-temp", 1.0);
        Vars.GLOBAL.set("nested", List.of("alpha", 3.0, true, List.of("inner", 9.0)));
        Vars.save(f);
        Vars.save(f);   // second save creates .bak
        ok("backup created", Files.exists(dir.resolve("vars.sk.bak")));
        ok("no tmp file left behind", !Files.exists(dir.resolve("vars.sk.tmp")));
        Vars.GLOBAL.clear("");
        fresh();
        int skipped = Vars.load(f);
        ok("round trip number", Types.toNum(Vars.GLOBAL.get("a")) == 5.0);
        ok("round trip escaped string", "hello\tworld\nline2".equals(Vars.GLOBAL.get("s::1")));
        ok("round trip boolean", Boolean.TRUE.equals(Vars.GLOBAL.get("flag")));
        Object nested = Vars.GLOBAL.get("nested");
        ok("round trip nested list", nested instanceof List<?> l && l.size() == 4 && "alpha".equals(l.get(0)) && l.get(1).equals(3.0) && l.get(2).equals(true) && l.get(3) instanceof List<?> inner && inner.equals(List.of("inner", 9.0)));
        ok("temp variable not persisted", Vars.GLOBAL.get("-temp") == null);
        ok("clean file skips nothing", skipped == 0);

        // 11. corrupt lines are skipped, good lines survive
        Files.writeString(f, "good\tn\t42.0\nbroken line without tabs\nbad\tn\tnot-a-number\nweird\tzz\tx\nalso_good\ts\tfine\n");
        Vars.GLOBAL.clear("");
        fresh();
        skipped = Vars.load(f);
        ok("3 corrupt lines skipped", skipped == 3);
        ok("good lines still loaded", Types.toNum(Vars.GLOBAL.get("good")) == 42.0 && "fine".equals(Vars.GLOBAL.get("also_good")));
        ok("corrupt lines reported", ERRS.size() == 3);

        // 12. missing main file restores from .bak
        Vars.GLOBAL.clear("");
        fresh();
        Files.writeString(dir.resolve("v2.sk.bak"), "k\tn\t7.0\n");
        Vars.load(dir.resolve("v2.sk"));
        ok("restored from .bak", Types.toNum(Vars.GLOBAL.get("k")) == 7.0);

        // 13. async save snapshots then writes on IO thread
        Vars.GLOBAL.clear("");
        Vars.GLOBAL.set("async", 1.0);
        Path af = dir.resolve("async.sk");
        Vars.saveAsync(af).get();
        Vars.GLOBAL.set("async", 999.0);   // mutated after snapshot - file must hold the old value
        Vars.GLOBAL.clear("");
        Vars.load(af);
        ok("async save wrote snapshot", Types.toNum(Vars.GLOBAL.get("async")) == 1.0);

        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
