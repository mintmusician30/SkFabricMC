package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class PumpkinBatch20Test {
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
        CoreSyntax.registerFallbacks();
        t("md5 hash", "out \"abc\" hash with MD5", "900150983cd24fb0d6963f7d28e17f72");
        t("sha-256 hash", "out \"abc\" hash with SHA-256", "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        t("percent of", "out 50% of 80", "40");
        t("strict camel", "out strict camel case \"hello big world\"", "helloBigWorld");
        t("lenient pascal", "out \"hello big world\" in lenient pascal case", "HelloBigWorld");
        System.out.println(fails == 0 ? "PumpkinBatch20Test: " + checks + " checks passed" : "FAILURES: " + fails);
        if (fails > 0) System.exit(1);
    }
}
