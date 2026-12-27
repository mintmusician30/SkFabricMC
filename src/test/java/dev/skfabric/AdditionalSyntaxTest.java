package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Engine tests for AdditionalSyntax: executables, keyed/indexed, lead drop, directions, fireworks, banner items, and the two new events. */
public final class AdditionalSyntaxTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>(), CALLS = new ArrayList<>();
    static int fails, checks;

    static String run(String script, String event, java.util.function.Consumer<Ctx> fill) {
        Bus.clear(); OUT.clear(); ERR.clear(); CALLS.clear();
        List<String> le = Parser.load("t.sk", script);
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire(event, fill);
        for (int i = 0; i < 50; i++) Bus.tick();
        return String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR);
    }
    static void eq(String name, String got, String expected) {
        checks++;
        if (got.equals(expected)) System.out.println("ok   " + name);
        else { fails++; System.out.println("FAIL " + name + "\n  expected [" + expected + "]\n  got      [" + got + "]"); }
    }
    static String t(String body) {
        StringBuilder sb = new StringBuilder("on test:\n"); for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        return run(sb.toString(), "test", c -> {});
    }
    static String tf(String funcs, String body) {
        StringBuilder sb = new StringBuilder(funcs).append("on test:\n    delete {::log::*}\n"); for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        return run(sb.toString(), "test", c -> {});
    }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.event("lead", "lead", null);          // stand-ins for Minecraft-layer events that the engine suite cannot register
        Syntax.event("lead2", "lead2", null);
        Syntax.event("unleash", "unleash", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        Syntax.expr("origin", a -> Expr.fn(c -> new Regions.Point("w", 10, 64, 10)));
        Types.resolver("location", t -> t.equalsIgnoreCase("origin") ? new Regions.Point("w", 10, 64, 10) : null);
        Syntax.expr("[the] other spot", a -> Expr.fn(c -> new Regions.Point("w", 0, 0, 0)));
        CoreSyntax.registerFallbacks();
        AdditionalSyntax.hooks = new AdditionalSyntax.Hooks() {
            public void growTree(String type, Object loc) { CALLS.add("tree " + type + " " + loc); }
            public void launchFirework(List<AdditionalSyntax.FireworkSpec> e, Object loc, int d) { CALLS.add("fw " + e.size() + " " + e.get(0).shape() + " " + e.get(0).colors().size() + " d" + d + " " + loc); }
            public void senseDisturbance(Object en, Object loc) { CALLS.add("sense " + en + " " + loc); }
        };
        String fnDef = "function greet(n: text, m: text = \"x\") :: text:\n    add \"called:\" + {_n} + \":\" + {_m} to {::log::*}\n    return {_n}\n";

        // ---------------- run / execute %executable%
        eq("run function named, no args", tf(fnDef, "run function named \"greet\"\nout size of {::log::*}"), " ERR[[t.sk] t.sk, line 6: Function greet is missing parameter 'n']");
        eq("run executable with arguments", tf(fnDef, "run function named \"greet\" with arguments \"a\", \"b\"\nout {::log::*}"), "called:a:b");
        eq("execute executable with one argument", tf(fnDef, "execute function named \"greet\" with arguments \"solo\"\nout {::log::*}"), "called:solo:x");
        eq("result of running executable", tf(fnDef, "out result of running function named \"greet\" with arguments \"result\""), "result");
        eq("execute by bare name (defined earlier)", tf(fnDef, "execute greet with arguments \"bare\"\nout {::log::*}"), "called:bare:x");
        eq("run executable stored in a variable", tf(fnDef, "set {_f} to function named \"greet\"\nrun {_f} with arguments \"v\"\nout {::log::*}"), "called:v:x");
        eq("unknown executable name is an error", tf(fnDef, "run function named \"nope\""), " ERR[[t.sk] t.sk, line 6: Unknown function 'nope']");
        eq("function call is rejected, not double-run", tf(fnDef, "run greet(\"q\")\nout size of {::log::*}"), " ERR[[t.sk] t.sk, line 6: Expected a function reference, not a function call (use `function named \"name\"` or the plain name)]");
        eq("non-function value is an error", tf(fnDef, "run 5"), " ERR[[t.sk] t.sk, line 6: Expected a function to run but got 5]");
        eq("existing 'run function %string%' still works", tf(fnDef, "run function \"greet\" with arguments \"old\"\nout {::log::*}"), "called:old:x");

        // ---------------- keyed / indexed
        eq("keyed keeps list keys", t("set {_a::x} to 1\nset {_a::y} to 2\nset {_b::*} to keyed {_a::*}\nout indices of {_b::*}"), "x and y");
        eq("indexed keeps list keys", t("set {_a::first} to \"p\"\nset {_a::second} to \"q\"\nset {_b::*} to indexed {_a::*}\nout {_b::second}"), "q");
        eq("keyed of an unkeyed list numbers it", t("set {_b::*} to keyed (1, 2, 3)\nout {_b::2}"), "2");
        eq("keyed of nothing is empty", t("set {_b::*} to keyed {_none::*}\nout size of {_b::*}"), "0");

        // ---------------- lead / leash drop control
        String drop = "on lead:\n    %s\n    out \"%s\"\n";
        eq("default: lead will not drop", run("on lead:\n    if the lead will drop:\n        out \"yes\"\n    else:\n        out \"no\"\n", "lead", c -> {}), "no");
        eq("force the lead to drop", run("on lead:\n    force the lead to drop\n    if the lead will drop:\n        out \"yes\"\n", "lead", c -> {}), "yes");
        eq("allow the leash item to drop", run("on lead:\n    allow leash item to drop\n    if the leash item will drop:\n        out \"ok\"\n", "lead", c -> {}), "ok");
        eq("vanilla true then blocked", run("on lead:\n    block the lead from dropping\n    if the lead won't drop:\n        out \"blocked\"\n", "lead", c -> c.set("lead-drop", true)), "blocked");
        eq("prevent leash from dropping", run("on lead:\n    prevent leash item from dropping\n    if the leash will not be dropped:\n        out \"blocked\"\n", "lead", c -> c.set("lead-drop", true)), "blocked");
        eq("disallow lead from dropping", run("on lead:\n    disallow the lead from dropping\n    if the lead item will not drop:\n        out \"blocked\"\n", "lead", c -> c.set("lead-drop", true)), "blocked");
        eq("will be dropped reads vanilla true", run("on lead:\n    if the lead will be dropped:\n        out \"drops\"\n", "lead", c -> c.set("lead-drop", true)), "drops");
        eq("force after block wins", run("on lead:\n    block the lead from dropping\n    force the lead to drop\n    if the lead will drop:\n        out \"drops\"\n", "lead", c -> {}), "drops");
        eq("lead-drop key written by effect", String.valueOf(leadKey()), "false");
        eq("loop over keyed list exposes loop-index", t("set {_a::x} to 1\nset {_a::y} to 2\nloop keyed {_a::*}:\n    out loop-index"), "x|y");

        // ---------------- unleash reason (existing catalogue pattern, producer is the mixin)
        eq("unleash reason reads the event key", run("on unleash:\n    out the unleash reason\n", "unleash", c -> c.set("unleash-reason", "distance")), "distance");
        eq("unleashing reason alias", run("on unleash:\n    out unleashing reason\n", "unleash", c -> c.set("unleash-reason", "holder gone")), "holder gone");
        eq("unleash reason absent is empty", run("on unleash:\n    out \"[%the unleash reason%]\"\n", "unleash", c -> {}), "[<none>]");

        // ---------------- trees with directions
        eq("tree of type above", t("grow a tree of type \"oak\" above origin"), "");
        eq("tree call recorded (above)", calls(t("grow a tree of type \"birch\" above origin")), "tree birch Point[world=w, x=10.0, y=65.0, z=10.0]");
        eq("tree north of", calls(t("create tree of type \"oak\" north of origin")), "tree oak Point[world=w, x=10.0, y=64.0, z=9.0]");
        eq("tree default type", calls(t("generate tree below origin")), "tree oak Point[world=w, x=10.0, y=63.0, z=10.0]");
        eq("treetype form", calls(t("grow \"spruce\" east of origin")), "tree spruce Point[world=w, x=11.0, y=64.0, z=10.0]");
        eq("catalogue slot with direction word", calls(t("grow \"jungle\" up origin")), "tree jungle Point[world=w, x=10.0, y=65.0, z=10.0]");
                eq("tree on a non-location errors", t("grow a tree of type \"oak\" above 5"), " ERR[[t.sk] t.sk, line 2: Expected a location, got 5]");
        eq("tree with unknown direction rejected at load", t("grow a tree of type \"oak\" sideways origin").startsWith("LOADFAIL") ? "loadfail" : "other", "loadfail");
        eq("catalogue directional location expression", t("out location north origin"), "Point[world=w, x=10.0, y=64.0, z=9.0]");

        // ---------------- fireworks
        eq("launch with effect", calls(t("launch a firework with effects \"large red ball\" at origin")), "fw 1 large_ball 1 d1 Point[world=w, x=10.0, y=64.0, z=10.0]");
        eq("deploy with power", calls(t("deploy \"red and blue star with trail\" at origin with power 3")), "fw 1 star 2 d3 Point[world=w, x=10.0, y=64.0, z=10.0]");
        eq("launch timed", calls(t("launch \"green creeper\" at origin timed 5")), "fw 1 creeper 1 d5 Point[world=w, x=10.0, y=64.0, z=10.0]");
        eq("launch duration keyword", calls(t("launch \"white burst\" at origin duration 2")), "fw 1 burst 1 d2 Point[world=w, x=10.0, y=64.0, z=10.0]");
        eq("two effects", calls(t("launch \"red ball\", \"blue star\" at origin")), "fw 2 small_ball 1 d1 Point[world=w, x=10.0, y=64.0, z=10.0]");
        eq("unknown effect text is an error", t("launch \"banana ball\" at origin"), " ERR[[t.sk] t.sk, line 2: Not a firework effect: banana ball]");
        eq("negative duration is an error", t("launch \"red ball\" at origin with power -1"), " ERR[[t.sk] t.sk, line 2: Firework duration must be between 0 and 127, got -1]");
        eq("huge duration is an error", t("launch \"red ball\" at origin with power 500"), " ERR[[t.sk] t.sk, line 2: Firework duration must be between 0 and 127, got 500]");

        // ---------------- sense disturbance with a direction
        eq("sense disturbance above", calls(t("make \"zed\" sense a disturbance above origin")), "sense zed Point[world=w, x=10.0, y=65.0, z=10.0]");
        eq("sense disturbance west of", calls(t("make \"zed\" sense disturbance west of origin")), "sense zed Point[world=w, x=9.0, y=64.0, z=10.0]");
        eq("sense disturbance bad location", t("make \"zed\" sense disturbance below 3"), " ERR[[t.sk] t.sk, line 2: Expected a location, got 3]");

        // ---------------- banner pattern items
        eq("banner pattern item", t("out a creeper banner pattern item"), "creeper banner pattern");
        eq("banner pattern items plural, an", t("out an \"flower\" item"), "flower banner pattern");
        eq("banner pattern with long name", t("out \"field masoned\" item"), "field masoned banner pattern");
        eq("unknown banner pattern is an error", t("out \"banana\" item"), " ERR[[t.sk] t.sk, line 2: Unknown banner pattern: banana]");

        // ---------------- events
        eq("vehicle block collision (no filter)", run("on vehicle block collision:\n    out \"hit \" + \"%event-block%\"\n", "vehicle block collision", c -> c.set("block", "stone")), "hit stone");
        eq("vehicle block collision with filter matches", run("on vehicle block collision with \"stone\":\n    out \"stone hit\"\n", "vehicle block collision", c -> c.set("block", "stone")), "stone hit");
        eq("vehicle block collision of filter rejects", run("on vehicle block collision of \"dirt\":\n    out \"dirt hit\"\n", "vehicle block collision", c -> c.set("block", "stone")), "");
        eq("vehicle block collision with a stone", run("on vehicle block collision with a \"stone\":\n    out \"ok\"\n", "vehicle block collision", c -> c.set("block", "minecraft:stone")), "ok");
        eq("vehicle block collision can be cancelled flag", String.valueOf(Bus.fire("vehicle block collision", c -> c.set("block", "stone")).cancelled), "false");
        eq("can build check exposes block+player+vanilla result", run("on block can build check:\n    out \"%event-block%/%event-player%/%event-can-build%\"\n", "block can build", c -> c.set("block", "dirt").set("player", "Alex").set("can-build", true)), "dirt/Alex/true");
        eq("can build check alias without 'block'", run("on can build check:\n    out \"seen\"\n", "block can build", c -> {}), "seen");
        eq("can build: vanilla true, silent script keeps true", String.valueOf(canBuildResult(true, "out \"noop\"")), "true");
        eq("can build: vanilla false, silent script keeps false", String.valueOf(canBuildResult(false, "out \"noop\"")), "false");
        eq("can build: script sets event-can-build to true", String.valueOf(canBuildResult(false, "set event-can-build to true")), "true");
        eq("can build: script sets event-can-build to false", String.valueOf(canBuildResult(true, "set event-can-build to false")), "false");
        eq("can build: cancel denies even when vanilla allows", String.valueOf(canBuildResult(true, "cancel the event")), "false");
        eq("can build: cancel beats an explicit allow", String.valueOf(canBuildResult(false, "set event-can-build to true\ncancel the event")), "false");

        // ---------------- no Minecraft layer installed: clear error
        AdditionalSyntax.Hooks saved = AdditionalSyntax.hooks;
        AdditionalSyntax.hooks = new AdditionalSyntax.Hooks() {
            public void growTree(String t, Object l) { throw new SkriptException("Growing a tree needs the Minecraft layer"); }
            public void launchFirework(List<AdditionalSyntax.FireworkSpec> e, Object l, int d) {}
            public void senseDisturbance(Object e, Object l) {}
        };
        eq("hook failure surfaces as error", t("grow a tree of type \"oak\" above origin"), " ERR[[t.sk] t.sk, line 2: Growing a tree needs the Minecraft layer]");
        AdditionalSyntax.hooks = saved;

        // ---------------- compatibility with existing syntax
        eq("existing 3 blocks above still works", t("out 3 blocks above origin"), "Point[world=w, x=10.0, y=67.0, z=10.0]");
        eq("existing 'run function' unaffected by executable resolver", tf(fnDef, "run function \"greet\" with arguments \"z\"\nout {::log::*}"), "called:z:x");

        System.out.println("AdditionalSyntaxTest: " + (checks - fails) + "/" + checks + " checks passed");
        if (fails > 0) System.exit(1);
    }

    static String calls(String r) { return r.isEmpty() ? String.join("|", CALLS) : r; }
    static Object leadKey() {
        Bus.clear(); Parser.load("k.sk", "on lead2:\n    block the lead from dropping\n");
        return Bus.fire("lead2", x -> x.set("lead-drop", true)).get("lead-drop");
    }
    static boolean canBuildResult(boolean vanilla, String effect) {
        Bus.clear();
        StringBuilder sb = new StringBuilder("on block can build check:\n"); for (String l : effect.split("\n")) sb.append("    ").append(l).append("\n");
        Parser.load("b.sk", sb.toString());
        return AdditionalSyntax.canBuildResult(Bus.fire("block can build", c -> c.set("can-build", vanilla)));
    }
}
