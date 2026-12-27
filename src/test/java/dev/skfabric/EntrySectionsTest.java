package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class EntrySectionsTest {
    static int fails = 0, checks = 0;
    static void ok(String n, boolean c) { checks++; if (c) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n); } }
    static List<String> out = new ArrayList<>();
    static List<String> run(String body) {
        out.clear(); Bus.clear();
        List<String> errs = Parser.load("t.sk", "on go:\n    " + body.replace("\n", "\n    ") + "\n");
        if (!errs.isEmpty()) { out.add("LOADERR " + errs); return new ArrayList<>(out); }
        Bus.fire("go", c -> {});
        return new ArrayList<>(out);
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> out.add("ERR " + m);
        CoreSyntax.registerBasics();
        Syntax.event("go", "go", null);
        EntrySections.register("configure widget %string%", (c, a, e) -> out.add(Types.str(a[0].one(c)) + "|n=" + e.num("size", c, -1) + "|b=" + e.bool("shiny", c, false) + "|s=" + e.str("name", c, "none") + "|subs=" + e.subs().size()));
        CoreSyntax.registerFallbacks();

        ok("one-line form uses defaults", run("configure widget \"w\"").equals(List.of("w|n=-1.0|b=false|s=none|subs=0")));
        ok("entries are read", run("configure widget \"w\":\n    size: 3 + 2\n    name: \"bob\"\n    shiny: true").equals(List.of("w|n=5.0|b=true|s=bob|subs=0")));
        ok("flag-only entry", run("configure widget \"w\":\n    shiny").equals(List.of("w|n=-1.0|b=true|s=none|subs=0")));
        ok("nested section counted", run("configure widget \"w\":\n    add part:\n        size: 1").equals(List.of("w|n=-1.0|b=false|s=none|subs=1")));
        ok("entries evaluate variables", run("set {_x} to 7\nconfigure widget \"w\":\n    size: {_x}").equals(List.of("w|n=7.0|b=false|s=none|subs=0")));
        Syntax.effect("out %objects%", (c, x) -> out.add(Types.join(x[0].all(c))));
        Bus.clear(); out.clear(); Sched.clear();
        List<String> errs = Parser.load("t2.sk", "on go:\n    run 2 ticks later repeating every 3 ticks:\n        out \"t\"\n");
        ok("task section loads", errs.isEmpty());
        Bus.fire("go", c -> {});
        ok("nothing runs immediately", out.isEmpty());
        Sched.pump(); ok("not yet after 1 tick", out.isEmpty());
        Sched.pump(); ok("runs after 2 ticks", out.equals(List.of("t")));
        Sched.pump(); Sched.pump(); ok("not again before the period", out.size() == 1);
        Sched.pump(); ok("repeats after 3 more ticks", out.size() == 2);
        Bus.clear(); Sched.clear(); out.clear();
        Parser.load("t4.sk", "on go:\n    set {_n} to 0\n    while {_n} is less than 2 repeating every 1 tick:\n        add 1 to {_n}\n        out \"w\"\n");
        Bus.fire("go", c -> {});
        Sched.pump(); Sched.pump(); Sched.pump(); Sched.pump();
        ok("while-repeating stops when the condition fails", out.equals(List.of("w", "w")));
        Bus.clear(); out.clear(); Sched.clear();
        ok("wait for <timespan> parses", Parser.load("w1.sk", "on go:\n    wait for 2 ticks\n    out \"after\"\n").isEmpty());
        Bus.fire("go", c -> {}); ok("wait for delays", out.isEmpty()); Sched.pump(); Sched.pump(); ok("wait for continues", out.equals(List.of("after")));
        System.out.println(checks + " checks, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
}
