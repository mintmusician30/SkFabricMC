package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class PumpkinBatch17Test {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails, checks;
    static void t(String n, String body, String expected) {
        checks++; Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n"); for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        String got; if (!le.isEmpty()) got = "LOADFAIL " + le; else { Bus.fire("test", c -> {}); for (int i = 0; i < 50; i++) Bus.tick(); got = String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR); }
        if (got.equals(expected)) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n + "\n  expected [" + expected + "]\n  got      [" + got + "]"); }
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        Syntax.expr("origin", a -> Expr.fn(c -> new Regions.Point("w", 10, 64, 10)));
        CoreSyntax.registerFallbacks();
        t("3 blocks above", "out 3 blocks above origin", "Point[world=w, x=10.0, y=67.0, z=10.0]");
        t("2 blocks below", "out 2 blocks below origin", "Point[world=w, x=10.0, y=62.0, z=10.0]");
        t("north is -z", "out 5 blocks north of origin", "Point[world=w, x=10.0, y=64.0, z=5.0]");
        t("south is +z", "out 5 blocks south of origin", "Point[world=w, x=10.0, y=64.0, z=15.0]");
        t("east is +x", "out 1 block east of origin", "Point[world=w, x=11.0, y=64.0, z=10.0]");
        t("west is -x", "out 4 blocks west of origin", "Point[world=w, x=6.0, y=64.0, z=10.0]");
        t("one-block cardinal", "out the block west of origin", "Point[world=w, x=9.0, y=64.0, z=10.0]");
        t("chained", "out 1 block above 2 blocks east of origin", "Point[world=w, x=12.0, y=65.0, z=10.0]");
        t("non-location is an error", "out 3 blocks above 5", " ERR[[t.sk] t.sk, line 2: Expected a location to move from]");
        System.out.println("PumpkinBatch17Test: " + (checks - fails) + "/" + checks + " checks passed");
        if (fails > 0) System.exit(1);
    }
}
