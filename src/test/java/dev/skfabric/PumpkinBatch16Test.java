package dev.skfabric;

import dev.skfabric.engine.*;
import java.nio.file.*;
import java.util.*;

/** Batch 16: region syntax (records 563-569), multi-match event dispatch, `event-<name>` values (record 246). */
public final class PumpkinBatch16Test {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails = 0, checks = 0;

    static String run(String body, java.util.function.Consumer<Ctx> fill) {
        Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n");
        for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        if (!le.isEmpty()) return "LOADFAIL " + le;
        Bus.fire("test", fill);
        for (int i = 0; i < 200; i++) Bus.tick();
        return String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR);
    }
    static void t(String n, String body, String expected) { t(n, body, c -> {}, expected); }
    static void t(String n, String body, java.util.function.Consumer<Ctx> fill, String expected) {
        checks++; String got = run(body, fill);
        if (got.equals(expected)) System.out.println("ok   " + n);
        else { fails++; System.out.println("FAIL " + n + "\n  expected [" + expected + "]\n  got      [" + got + "]"); }
    }
    static void check(String n, boolean ok) { checks++; if (ok) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n); } }

    public static void main(String[] args) throws Exception {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Types.resolver("directions|direction", t -> List.of("north", "south", "east", "west", "above", "below").contains(t.toLowerCase(Locale.ROOT).trim()) ? t.toLowerCase(Locale.ROOT).trim() : null);
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        Syntax.expr("pt %number%", a -> Expr.fn(c -> new Regions.Point("w", Types.toNum(a[0].one(c)), 64, Types.toNum(a[0].one(c)))));
        Syntax.expr("pt in other world %number%", a -> Expr.fn(c -> new Regions.Point("nether", Types.toNum(a[0].one(c)), 64, Types.toNum(a[0].one(c)))));
        CoreSyntax.registerFallbacks();
        Regions.clear();

        // ---------------- region creation + 563 contains ----------------
        t("create + named lookup", "create region \"spawn\" from pt 0 to pt 10\nout region named \"spawn\"", "spawn");
        t("563-00 region contains", "if region \"spawn\" contains pt 5:\n    out \"in\"", "in");
        t("563-00 outside", "if region \"spawn\" contains pt 11:\n    out \"in\"\nelse:\n    out \"out\"", "out");
        t("563-02 does not contain", "if region \"spawn\" doesn't contain pt 11:\n    out \"nc\"", "nc");
        t("563-01 is in region", "if pt 3 is in region \"spawn\":\n    out \"yes\"", "yes");
        t("563-01 is part of", "if pt 3 is part of the region \"spawn\":\n    out \"yes\"", "yes");
        t("563-03 is not in region", "if pt 30 is not in region \"spawn\":\n    out \"no\"", "no");
        t("other world is not inside", "if pt in other world 5 is in region \"spawn\":\n    out \"WRONG\"\nelse:\n    out \"ok\"", "ok");
        t("unknown region contains nothing", "if region \"nope\" contains pt 5:\n    out \"WRONG\"\nelse:\n    out \"ok\"", "ok");
        t("plain string contains still works", "if \"abcd\" contains \"bc\":\n    out \"str\"", "str");
        t("plain 'is in' still works", "if \"b\" is in \"abc\":\n    out \"str\"", "str");
        t("region object via named expression", "set {_r} to region named \"spawn\"\nif region {_r} contains pt 1:\n    out \"obj\"", "obj");

        // ---------------- 565 member / owner, 566 members / owners ----------------
        t("add member and owner", "add \"Bob\" as member of region \"spawn\"\nadd \"Alice\" as owner of region \"spawn\"\nout members of region \"spawn\"\nout owners of region \"spawn\"", "bob|alice");
        t("565-00 member", "if \"Bob\" is a member of region \"spawn\":\n    out \"m\"", "m");
        t("565-00 not member", "if \"Carl\" is a member of region \"spawn\":\n    out \"WRONG\"\nelse:\n    out \"nm\"", "nm");
        t("565-01 isn't member", "if \"Carl\" isn't a member of region \"spawn\":\n    out \"nm\"", "nm");
        t("565-02 owner", "if \"alice\" is an owner of region \"spawn\":\n    out \"o\"", "o");
        t("565-03 member is not owner", "if \"Bob\" is not an owner of region \"spawn\":\n    out \"no\"", "no");
        t("566-01 possessive members", "out region \"spawn\"'s members", "bob");
        t("566 all owners of", "out all owners of region \"spawn\"", "alice");
        t("remove member", "remove \"Bob\" as member of region \"spawn\"\nout size of members of region \"spawn\"", "0");

        // ---------------- 564 build permission ----------------
        t("564-00 free outside regions", "if \"Zed\" can build at pt 50:\n    out \"free\"", "free");
        t("564-01 blocked inside region", "if \"Zed\" can't build at pt 5:\n    out \"blocked\"", "blocked");
        t("564-00 owner may build inside", "if \"Alice\" can build at pt 5:\n    out \"owner\"", "owner");
        t("564 allowed to build", "if \"Zed\" is not allowed to build at pt 5:\n    out \"na\"", "na");
        t("564 member may build after being added", "add \"Zed\" as member of region \"spawn\"\nif \"Zed\" is allowed to build at pt 5:\n    out \"member\"", "member");

        // ---------------- 567 blocks, 568 regions at ----------------
        t("create tiny region", "create region \"tiny\" from pt 100 to pt 100\nout size of blocks in region \"tiny\"", "1");
        t("567 blocks content", "out blocks of region \"tiny\"", "w:100,64,100");
        t("568 regions at (smallest first)", "out regions at pt 5\nout regions at pt 100", "spawn|tiny");
        Regions.create("eastward", new Regions.Point("w", 1, 64, 0), new Regions.Point("w", 1, 64, 0));
        t("568 directional regions east of a location", "out regions east pt 0", "eastward and spawn");
        t("568 directional regions above a location", "out regions above pt 0", "<none>");
        t("568 overlapping, ordered smallest first", "create region \"inner\" from pt 2 to pt 3\nout regions at pt 2", "inner and spawn");
        t("567 huge region is refused", "create region \"huge\" from pt 0 to pt 5000\nout size of blocks of region \"huge\"", " ERR[[t.sk] t.sk, line 3: Region 'huge' has 25010001 blocks; listing is limited to 100000]");
        t("bad region name is rejected", "create region \"bad name!\" from pt 0 to pt 1", " ERR[[t.sk] t.sk, line 2: Region names may only use letters, digits, '_', '-' and '.' (max 64 characters): 'bad name!']");
        t("delete region", "delete region \"tiny\"\nout region named \"tiny\"", "<none>");
        t("delete unknown region errors", "delete region \"tiny\"", " ERR[[t.sk] t.sk, line 2: No region named 'tiny']");

        // ---------------- 569 events ----------------
        Regions.Region spawn = Regions.get("spawn");
        checks++;
        { Bus.clear(); OUT.clear();
          List<String> le = Parser.load("e.sk", "on region enter:\n    out \"enter \" + event-region\non leaving region \"spawn\":\n    out \"leave-spawn\"\non exit of a region:\n    out \"leave-any\"\non enter of the region \"other\":\n    out \"WRONG\"\n");
          Bus.fire("region enter", c -> c.set("region", spawn));
          Bus.fire("region leave", c -> c.set("region", spawn));
          for (int i = 0; i < 50; i++) Bus.tick();
          String got = String.join("|", OUT);
          if (le.isEmpty() && got.equals("enter spawn|leave-spawn|leave-any")) System.out.println("ok   569 events with and without region filter");
          else { fails++; System.out.println("FAIL 569 events: load=" + le + " got=" + got); } }

        // ---------------- tracker: enter / leave bookkeeping ----------------
        Regions.clear();
        Regions.create("a", new Regions.Point("w", 0, 0, 0), new Regions.Point("w", 9, 9, 9));
        Regions.create("b", new Regions.Point("w", 5, 0, 5), new Regions.Point("w", 20, 9, 20));
        Regions.Move m1 = Regions.update("p1", new Regions.Point("w", 1, 1, 1));
        check("update: first position enters a", m1.entered().size() == 1 && m1.entered().get(0).name.equals("a") && m1.left().isEmpty());
        Regions.Move m2 = Regions.update("p1", new Regions.Point("w", 6, 1, 6));
        check("update: overlap enters b only", m2.entered().size() == 1 && m2.entered().get(0).name.equals("b") && m2.left().isEmpty());
        Regions.Move m3 = Regions.update("p1", new Regions.Point("w", 15, 1, 15));
        check("update: leaves a", m3.left().size() == 1 && m3.left().get(0).name.equals("a") && m3.entered().isEmpty());
        check("update: standing still reports nothing", Regions.update("p1", new Regions.Point("w", 15, 1, 15)).isEmpty());
        Regions.Move m4 = Regions.update("p1", new Regions.Point("nether", 15, 1, 15));
        check("update: other world leaves b", m4.left().size() == 1 && m4.left().get(0).name.equals("b"));
        Regions.delete("b"); Regions.update("p2", new Regions.Point("w", 6, 1, 6)); Regions.delete("a");
        check("update: deleted region is never reported", Regions.update("p2", new Regions.Point("w", 99, 1, 99)).isEmpty());

        // ---------------- persistence ----------------
        Regions.clear();
        Regions.Region r = Regions.create("keep", new Regions.Point("w", 3, 4, 5), new Regions.Point("w", -1, -2, -3));
        r.owners.add("u1"); r.members.add("u2"); r.members.add("u3");
        Path f = Files.createTempFile("regions", ".tsv");
        Regions.save(f);
        Files.writeString(f, Files.readString(f) + "garbage line\nbad\tw\tx\t1\t1\t1\t1\t1\t\t\n", java.nio.charset.StandardCharsets.UTF_8);
        int loaded = Regions.load(f);
        Regions.Region back = Regions.get("KEEP");
        check("persistence: round trip, bad lines skipped", loaded == 1 && back != null && back.minX == -1 && back.maxY == 4 && back.minZ == -3 && back.owners.contains("u1") && back.members.size() == 2);
        Files.deleteIfExists(f);
        Regions.Region c1 = Regions.create("keep", new Regions.Point("w", 0, 0, 0), new Regions.Point("w", 1, 1, 1));
        check("redefining a region keeps its people", c1.owners.contains("u1") && c1.maxX == 1);
        check("persistence: missing file loads nothing", Regions.load(Path.of("/nonexistent/regions.tsv")) == 0);
        boolean threw = false; try { Regions.create("x", new Regions.Point("w", 0, 0, 0), new Regions.Point("nether", 1, 1, 1)); } catch (SkriptException e) { threw = true; }
        check("corners in different worlds are rejected", threw);

        // ---------------- event dispatch tries every match ----------------
        Regions.clear();
        Syntax.event("broad move", "%object% move", a -> { throw new SkriptException("not an entity type"); });
        Syntax.event("block move", "block mov(e|ing)", null);
        checks++;
        { Bus.clear(); OUT.clear();
          List<String> le = Parser.load("d.sk", "on block move:\n    out \"block\"\n");
          Bus.fire("block move", c -> {}); Bus.fire("broad move", c -> {});
          for (int i = 0; i < 20; i++) Bus.tick();
          if (le.isEmpty() && String.join("|", OUT).equals("block")) System.out.println("ok   event: failing broad pattern falls through to the specific one");
          else { fails++; System.out.println("FAIL event fallthrough: load=" + le + " out=" + OUT); } }
        checks++;
        { Bus.clear(); List<String> le = Parser.load("d2.sk", "on nonsense thing happening:\n    stop\n");
          if (!le.isEmpty() && le.get(0).contains("Unknown event")) System.out.println("ok   event: unknown event still reports a clear error");
          else { fails++; System.out.println("FAIL unknown event error: " + le); } }
        checks++;
        { Bus.clear(); List<String> le = Parser.load("d3.sk", "on x move:\n    stop\n");
          if (!le.isEmpty() && le.get(0).contains("Can't understand this expression")) System.out.println("ok   event: when every match fails, the first real error is reported");
          else { fails++; System.out.println("FAIL first error: " + le); } }

        // ---------------- record 246: event-<anything> ----------------
        t("event-<name> reads any event value", "out event-old-target\nout event-thing", c -> c.set("old-target", "mob").set("thing", "x"), "mob|x");
        t("event-<name> is empty when unset", "out event-never-set", "<none>");
        t("event-region resolves", "out event-region", c -> c.set("region", "R"), "R");

        System.out.println("PumpkinBatch16Test: " + (checks - fails) + "/" + checks + " checks passed");
        if (fails > 0) System.exit(1);
    }
}
