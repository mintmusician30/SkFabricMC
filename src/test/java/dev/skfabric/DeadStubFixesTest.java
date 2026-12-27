package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

/** Regression tests for dead context stubs whose producers were missing (build-9 stub report). */
public final class DeadStubFixesTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails, checks;
    static void t(String n, String body, String expected) {
        checks++; Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n"); for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        String got; if (!le.isEmpty()) got = "LOADFAIL " + le; else { Bus.fire("test", c -> {}); for (int i = 0; i < 50; i++) Bus.tick(); got = String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR); }
        if (got.equals(expected)) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n + "\n  expected [" + expected + "]\n  got      [" + got + "]"); }
    }
    static void ev(String n, String body, java.util.function.Consumer<Ctx> fill, String expected) {
        checks++; Bus.clear(); OUT.clear(); ERR.clear();
        List<String> le = Parser.load("t.sk", "on test:\n    " + body + "\n");
        String got; if (!le.isEmpty()) got = "LOADFAIL " + le; else { Bus.fire("test", fill); got = String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR); }
        if (got.equals(expected)) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n + "\n  expected [" + expected + "]\n  got      [" + got + "]"); }
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        t("loop counter counts iterations from 1", "loop \"a\", \"b\", \"c\":\n    out loop counter", "1|2|3");
        t("loop iteration alias", "loop \"a\", \"b\":\n    out loop iteration", "1|2");
        t("loop counter independent of keyed index", "set {_k::x} to 5\nset {_k::y} to 6\nloop {_k::*}:\n    out loop counter", "1|2");
        t("loop counter restored after loop", "loop \"a\":\n    out loop counter\nout \"[%loop counter%]\"", "1|[<none>]");
        t("nested loops keep own counter", "loop \"a\", \"b\":\n    loop \"x\", \"y\", \"z\":\n        out loop counter\n    out loop counter", "1|2|3|1|1|2|3|2");
        t("reduced value is the accumulator", "set {_l::*} to 1, 2, 3, 4\nout {_l::*} reduced with [reduced value + input]", "10");
        t("accumulator alias", "set {_l::*} to 2, 3, 4\nout {_l::*} folded to (accumulator * input)", "24");
        t("folded value alias", "set {_l::*} to 1, 2, 3\nout {_l::*} reduced with [folded value + input]", "6");
        t("reduced value outside reduce is empty", "out \"[%reduced value%]\"", "[<none>]");
        t("existing 'result' still works", "set {_l::*} to 1, 2, 3, 4\nout {_l::*} reduced with [result + input]", "10");
        t("last caught runtime errors after catch", "catch runtime errors:\n    run function \"nope\"\nout last caught runtime errors", "t.sk, line 3: Unknown function 'nope'");
        t("last caught errors empty without error", "out \"[%last caught runtime errors%]\"", "[<none>]");
        checks++; Bus.clear(); OUT.clear();
        List<String> le = Parser.load("bad.sk", "on test:\n    out last parse error\non test:\n    this is not valid syntax at all\n");
        Bus.fire("test", c -> {});
        boolean ok = !le.isEmpty() && OUT.size() == 1 && OUT.get(0).equals(le.get(le.size() - 1));
        if (ok) System.out.println("ok   last parse error reports the real load error"); else { fails++; System.out.println("FAIL last parse error: load errors " + le + " out " + OUT); }
        checks++; Bus.clear(); OUT.clear();
        Parser.load("good.sk", "on test:\n    out \"[%last parse error%]\"\n"); Bus.fire("test", c -> {});
        if (OUT.equals(List.of("[<none>]"))) System.out.println("ok   no parse error after a clean load"); else { fails++; System.out.println("FAIL clean load: " + OUT); }
        t("scripts lists the loaded script", "out size of (all scripts)", "1");
        t("loaded scripts names the file", "out loaded scripts", "t.sk");
        t("script named matches by name", "out script named \"t\"", "t.sk");
        t("script named with no match is empty", "out size of (script named \"zzz\")", "0");
        t("disabled scripts is empty in the engine", "out size of (disabled scripts)", "0");
        t("scripts in unknown directory is empty", "out size of (scripts in directory \"nodir\")", "0");
        // consumer side of the event-value stubs: the Minecraft hooks write these keys (see McExtra, GenPiglinBarterMixin, GenBeaconEffectMixin, GenEntityTransformMixin)
        ev("explosion yield", "out the explosion yield", c -> c.set("explosion-yield", 0.25).set("explosion-radius", 4.0), "0.25");
        ev("explosion radius", "out the explosion radius", c -> c.set("explosion-yield", 0.25).set("explosion-radius", 4.0), "4");
        ev("explosion size alias", "out explosion size", c -> c.set("explosion-radius", 4.0), "4");
        ev("yield of the explosion", "out yield of the explosion", c -> c.set("explosion-yield", 1.0), "1");
        ev("radius of the explosion", "out the radius of the explosion", c -> c.set("explosion-yield", 0.5).set("explosion-radius", 3.0), "3");
        ev("explosion yield without explosion is empty", "out \"[%explosion yield%]\"", c -> {}, "[<none>]");
        ev("barter drops", "out the barter drops", c -> c.set("barter-drops", new ArrayList<>(List.of("gravel", "string"))), "gravel and string");
        ev("repair amount", "out the repair amount", c -> c.set("repair-amount", 7.0), "7");
        ev("fertilized blocks", "out the fertilized blocks", c -> c.set("fertilized-blocks", new ArrayList<>(List.of("b1"))), "b1");
        ev("applied beacon effect", "out the applied beacon effect", c -> c.set("applied-beacon-effect", new ArrayList<>(List.of("speed", "haste"))), "speed and haste");
        ev("transform reason", "out the transforming reason", c -> c.set("transform-reason", "conversion"), "conversion");
        ev("protocol version", "out the protocol version", c -> c.set("protocol-version", 775.0), "775");
        ev("projectile force producer key", "out projectile force", c -> c.set("projectile-force", 1.5), "1.5");
        ev("healing amount producer key", "out healing amount", c -> c.set("heal-amount", 6.0), "6");
        ev("inventory close reason producer key", "out inventory closing reason", c -> c.set("inventory-close-reason", "player"), "player");
        ev("affected entities producer key", "out affected entities", c -> c.set("affected-entities", List.of("zombie", "skeleton")), "zombie and skeleton");
        ev("absorbed blocks producer key", "out absorbed blocks", c -> c.set("absorbed-blocks", List.of("water block")), "water block");
        ev("moved blocks producer key", "out moved blocks", c -> c.set("moved-blocks", List.of("stone block")), "stone block");
        ev("hatching entity type producer key", "out hatching entity type", c -> c.set("hatching-entity-type", "chicken"), "chicken");
        ev("hatching number producer key", "out hatching number", c -> c.set("hatching-number", 4.0), "4");
        ev("loaded server icon producer key", "out loaded server icon", c -> c.set("server-icon", "server-icon-bytes"), "server-icon-bytes");
        t("Skript config compatibility alias exposes a real config node", "out node \"max-steps-per-run\" of (skript config)", "2000000");
        t("nodes of keyed variable returns node names", "set {_n::alpha} to 1\nset {_n::beta} to 2\nout nodes of {_n::*}", "alpha and beta");
        t("node value reads keyed variable", "set {_n::alpha} to 42\nout node \"alpha\" of {_n::*}", "42");
        System.out.println("DeadStubFixesTest: " + (checks - fails) + "/" + checks + " checks passed");
        if (fails > 0) System.exit(1);
    }
}
