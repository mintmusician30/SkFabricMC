package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class PumpkinBatch12Test {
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
    static void ok(String n, boolean c) { checks++; if (c) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n); } }
    static boolean near(double a, double b) { return Math.abs(a - b) < 1e-9; }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        t("metadata unset", "out {_x}'s metadata \"k\"", "<none>");
        t("metadata set/get on text holder", "set {_h} to \"holder\"\nset {_h}'s metadata \"k\" to 5\nout {_h}'s metadata \"k\"", "5");
        t("metadata value tag wording", "set {_h} to \"h2\"\nset {_h}'s metadata value \"k\" to \"v\"\nout {_h}'s metadata tag \"k\"", "v");
        t("metadata delete", "set {_h} to \"h3\"\nset {_h}'s metadata \"k\" to 1\ndelete {_h}'s metadata \"k\"\nout {_h}'s metadata \"k\"", "<none>");
        t("metadata add", "set {_h} to \"h4\"\nset {_h}'s metadata \"n\" to 2\nadd 3 to {_h}'s metadata \"n\"\nout {_h}'s metadata \"n\"", "5");
        t("has metadata", "set {_h} to \"h5\"\nset {_h}'s metadata \"a\" to 1\nif {_h} has metadata \"a\":\n    out \"yes\"\nif {_h} doesn't have metadata \"b\":\n    out \"no-b\"", "yes|no-b");
        t("has metadata requires all", "set {_h} to \"h6\"\nset {_h}'s metadata \"a\" to 1\nif {_h} has metadata \"a\", \"b\":\n    out \"both\"\nelse:\n    out \"missing\"", "missing");
        t("recursive list", "set {_l::a} to 1\nset {_l::b::c} to 2\nout size of recursive {_l::*}", "2");

        Parser.load("bad.sk", "on test:\n    bogus nonsense here\n");
        ok("parse logs capture errors", PumpkinBatch12.lastParseLogs.size() == 1 && PumpkinBatch12.lastParseLogs.get(0).contains("bad.sk"));
        Parser.load("good.sk", "on test:\n    stop\n");
        ok("parse logs cleared after clean load", PumpkinBatch12.lastParseLogs.isEmpty());

        ok("north is -z", Arrays.equals(PumpkinBatch12.offset("north"), new int[]{0, 0, -1}));
        ok("east is +x", Arrays.equals(PumpkinBatch12.offset("East"), new int[]{1, 0, 0}));
        ok("beneath is -y", Arrays.equals(PumpkinBatch12.offset("beneath"), new int[]{0, -1, 0}));
        ok("unknown direction", PumpkinBatch12.offset("sideways") == null);
        double[] f0 = PumpkinBatch12.forward(0), f90 = PumpkinBatch12.forward(90);
        ok("yaw 0 forward +z", near(f0[2], 1) && near(f0[0], 0));
        ok("yaw 90 forward -x", near(f90[0], -1) && near(f90[2], 0));
        double[] r0 = PumpkinBatch12.right(0);
        ok("yaw 0 right is west (-x)", near(r0[0], -1) && near(r0[2], 0));
        if (fails > 0) { System.out.println(fails + " of " + checks + " FAILED"); System.exit(1); }
        System.out.println("PumpkinBatch12Test: " + checks + " checks passed");
    }
}
