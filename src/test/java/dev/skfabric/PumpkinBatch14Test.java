package dev.skfabric;

import dev.skfabric.engine.*;
import java.time.LocalTime;
import java.util.*;

public final class PumpkinBatch14Test {
    static int fails = 0, checks = 0;
    static void ok(String n, boolean c) { checks++; if (c) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n); } }
    public static void main(String[] args) {
        List<String> out = new ArrayList<>();
        Bus.errorSink = (m, e) -> out.add("ERR " + m);
        CoreSyntax.registerBasics();
        Syntax.effect("out %objects%", (c, a) -> out.add(Types.join(a[0].all(c))));
        CoreSyntax.registerFallbacks();

        ok("parse 18:00", PumpkinBatch14.parseMinutes("18:00") == 1080);
        ok("parse 6am", PumpkinBatch14.parseMinutes("6 am") == 360);
        ok("parse 12 am is midnight", PumpkinBatch14.parseMinutes("12am") == 0);
        ok("parse 12:30 pm", PumpkinBatch14.parseMinutes("12:30pm") == 750);
        ok("bare number not a time", PumpkinBatch14.parseMinutes("18") == -1);
        ok("invalid hour", PumpkinBatch14.parseMinutes("25:00") == -1);
        ok("game tick 6:00=0", PumpkinBatch14.gameTick(360) == 0);
        ok("game tick 18:00=12000", PumpkinBatch14.gameTick(1080) == 12000);
        ok("game tick 0:00=18000", PumpkinBatch14.gameTick(0) == 18000);

        Bus.clear();
        List<String> le = Parser.load("c.sk", "at 18:00:\n    out \"dusk\"\nat 9:30 in real time:\n    out \"real\"\nat 6:00 in world \"w1\":\n    out \"dawn\"\n");
        ok("clock headers load", le.isEmpty());
        PumpkinBatch14.gameClock("w1", "w1", 11999); ok("not yet", out.isEmpty());
        PumpkinBatch14.gameClock("w1", "w1", 12000); ok("fires at 12000", out.equals(List.of("dusk")));
        PumpkinBatch14.gameClock("w1", "w1", 12000); ok("fires once per tick value", out.size() == 1);
        PumpkinBatch14.gameClock("w1", "w1", 36000); ok("fires on next day", out.size() == 2);
        out.clear();
        PumpkinBatch14.now = () -> LocalTime.of(9, 29); Bus.tick(); ok("real clock early", out.isEmpty());
        PumpkinBatch14.now = () -> LocalTime.of(9, 30); Bus.tick(); Bus.tick(); ok("real clock fires once per minute", out.equals(List.of("real")));
        out.clear();
        Syntax.effect("spawn %object%", (c, a) -> c.ev.put("entity", "mob-" + Types.str(a[0].one(c))));
        Bus.clear(); out.clear();
        Syntax.event("go", "go", null);
        List<String> ls = Parser.load("s.sk", "on go:\n    spawn 3 of \"zombie\":\n        out entity\n    summon \"cow\":\n        out \"got %entity%\"\n    spawn \"pig\"\n    out \"after\"\n");
        Bus.fire("go", c -> {});
        ok("spawn section loads", ls.isEmpty());
        ok("spawn N of runs body N times with entity bound", out.equals(List.of("mob-zombie", "mob-zombie", "mob-zombie", "got mob-cow", "after")));
        out.clear();
        List<String> le2 = Parser.load("d.sk", "at banana:\n    stop\n");
        ok("non-time 'at' header is rejected", !le2.isEmpty());
        if (fails > 0) { System.out.println(fails + " of " + checks + " FAILED"); System.exit(1); }
        System.out.println("PumpkinBatch14Test: " + checks + " checks passed");
    }
}
