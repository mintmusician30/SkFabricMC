package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;

public final class SkBeeRemainingEngineTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails, checks;
    static void t(String n, String body, String expected) {
        checks++; Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n"); for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        String got; if (!le.isEmpty()) got = "LOADFAIL " + le; else { Bus.fire("test", c -> {}); for (int i = 0; i < 60; i++) Bus.tick(); got = String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR); }
        if (got.equals(expected)) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n + "\n  expected [" + expected + "]\n  got      [" + got + "]"); }
    }
    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();
        Types.resolver("player", s -> null);
        t("parse effect runs the line", "parse effect \"out 5\"", "5");
        t("parse effects runs several lines", "parse effects \"out 1\" and \"out 2\"", "1|2");
        t("parse effect bad line sets parse error", "parse effect \"zzz nonsense\"\nout \"after\"", "after");
        t("parse error readable", "parse effect \"zzz nonsense\"\nif last effect parse error is set:\n    out \"has error\"", "has error");
        t("skbee log", "skbee log \"hello\"", " ERR[[SkBee] hello]");
        t("skbee debug log", "skbee debug \"x\"", " ERR[[SkBee debug] x]");
        t("class info registered", "if class info by class \"player\" is registered:\n    out \"yes\"", "yes");
        t("class info not registered", "if class info with codename \"zzzunknown\" isn't registered:\n    out \"no\"", "no");
        t("cancel task by id", "run 2 ticks later:\n    out \"ran\"\nset {_id} to last task id\ncancel task with id {_id}", "");
        t("task runs without cancel", "run 2 ticks later:\n    out \"ran\"", "ran");
        t("repeating task cancelled from outside", "run 1 tick later repeating every 1 tick:\n    out \"tick\"\nstop tasks with ids last task id", "");
        t("switch case arrow effect", "set {_v} to 2\nswitch {_v}:\n    case 1 -> out \"one\"\n    case 2 -> out \"two\"\n    default -> out \"other\"", "two");
        t("switch default arrow effect", "set {_v} to 9\nswitch {_v}:\n    case 1 -> out \"one\"\n    default -> out \"other\"", "other");
        t("parse condition true", "if parse condition \"1 is 1\":\n    out \"yes\"", "yes");
        t("parse condition false", "if parse condition \"1 is 2\":\n    out \"yes\"\nout \"after\"", "after");
        t("parse condition bad sets error", "set {_r} to parse condition \"qqq nonsense zzz\"\nif last effect parse error is set:\n    out \"err\"", "err");
        t("parse effect as expression", "if parse effect \"out 7\":\n    out \"ok\"", "7|ok");
        t("current task id readable", "if current task id is set:\n    out \"set\"", "set");
        System.out.println(fails == 0 ? "SkBeeRemainingEngineTest: " + checks + " checks passed" : "FAILURES: " + fails);
        if (fails > 0) System.exit(1);
    }
}
