package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class PumpkinBatch15Test {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails = 0, checks = 0;
    static String run(String b) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n"); for (String l : b.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire("test", c -> {});
        return String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR);
    }
    static void t(String n, String b, String e) { checks++; String g = run(b); if (g.equals(e)) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n + "\n  expected [" + e + "]\n  got      [" + g + "]"); } }
    public static void main(String[] a) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, x) -> OUT.add(Types.join(x[0].all(c))));
        CoreSyntax.registerFallbacks();
        t("effect if true", "out \"yes\" if 1 is 1", "yes");
        t("effect if false", "out \"no\" if 1 is 2", "");
        t("set if", "set {_x} to 1\nset {_x} to 5 if {_x} is 1\nout {_x}", "5");
        t("quoted ' if ' is not a condition", "out \"a if b\"", "a if b");
        t("ternary expression untouched", "set {_x} to 3\nout \"big\" if {_x} > 2 else \"small\"", "big");
        t("bad effect with if reports the real error", "frobnicate if 1 is 1", "LOADFAIL [t.sk, line 2: Can't understand this effect: frobnicate if 1 is 1]");
        if (fails > 0) { System.out.println(fails + " of " + checks + " FAILED"); System.exit(1); }
        System.out.println("PumpkinBatch15Test: " + checks + " checks passed");
    }
}
