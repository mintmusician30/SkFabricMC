package dev.skfabric;

import dev.skfabric.engine.*;
import java.util.*;
import java.util.function.Consumer;

/**
 * Build-10 tests (engine side only): the context expressions that read the keys the new Minecraft hooks write, and the changeable
 * expressions whose edits the hooks read back. The Minecraft side (mixins, McProducers) cannot run here; see MIXIN_TEST_MATRIX.md.
 */
public final class BuildTenHooksTest {
    static final List<String> OUT = new ArrayList<>(), ERR = new ArrayList<>();
    static int fails, checks;

    /** Fires `on test` with the context filled by {@code fill}; returns the context after the script ran. */
    static Ctx run(String n, String body, Consumer<Ctx> fill, String expected, Consumer<Ctx> after) {
        checks++; Bus.clear(); OUT.clear(); ERR.clear();
        StringBuilder sb = new StringBuilder("on test:\n"); for (String l : body.split("\n")) sb.append("    ").append(l).append('\n');
        List<String> le = Parser.load("t.sk", sb.toString());
        String got; Ctx r = null;
        if (!le.isEmpty()) got = "LOADFAIL " + le;
        else { r = Bus.fire("test", fill); got = String.join("|", OUT) + (ERR.isEmpty() ? "" : " ERR" + ERR); }
        boolean ok = got.equals(expected);
        if (ok && after != null && r != null) { try { after.accept(r); } catch (AssertionError e) { ok = false; got += " AFTER: " + e.getMessage(); } }
        if (ok) System.out.println("ok   " + n); else { fails++; System.out.println("FAIL " + n + "\n  expected [" + expected + "]\n  got      [" + got + "]"); }
        return r;
    }
    static void eq(Object a, Object b, String what) { if (!Objects.equals(a, b)) throw new AssertionError(what + ": expected " + b + " got " + a); }

    public static void main(String[] args) {
        Bus.errorSink = (m, e) -> ERR.add(m);
        CoreSyntax.registerBasics();
        Syntax.event("test", "test", null);
        Syntax.effect("out %objects%", (c, a) -> OUT.add(Types.join(a[0].all(c))));
        EventKeyExprs.register();
        CoreSyntax.registerFallbacks();

        // ---- read-only context expressions fed by the new hooks
        run("heal amount reads the heal-amount key", "out heal amount", c -> c.set("heal-amount", 2.5), "2.5", null);
        run("absorbed blocks", "out size of absorbed blocks", c -> c.set("absorbed-blocks", new ArrayList<Object>(List.of("w1", "w2", "w3"))), "3", null);
        run("moved blocks", "out size of moved blocks", c -> c.set("moved-blocks", new ArrayList<Object>(List.of("a", "b"))), "2", null);
        run("affected entities", "out size of affected entities", c -> c.set("affected-entities", new ArrayList<Object>(List.of("e1", "e2", "e3", "e4"))), "4", null);
        run("hatching entity type", "out hatching entity type", c -> c.set("hatching-entity-type", "chicken"), "chicken", null);
        run("inventory close reason", "out inventory closing reason", c -> c.set("inventory-close-reason", "player"), "player", null);
        run("inventory close reason (unknown path)", "out inventory close cause", c -> c.set("inventory-close-reason", "unknown"), "unknown", null);
        run("loaded server icon", "out the loaded server icon", c -> c.set("server-icon", "server icon (1234 bytes)"), "server icon (1234 bytes)", null);

        // ---- projectile force: readable and changeable, the hook reads the key back
        run("projectile force reads", "out projectile force", c -> c.set("projectile-force", 3.0), "3", null);
        run("set projectile force", "set projectile force to 1.5", c -> c.set("projectile-force", 3.0).set("force", 3.0), "", r -> eq(r.get("projectile-force"), 1.5, "force"));
        run("add to projectile force", "add 1 to projectile force", c -> c.set("projectile-force", 3.0), "", r -> eq(r.get("projectile-force"), 4.0, "force"));
        run("remove from projectile force", "remove 1 from projectile force", c -> c.set("projectile-force", 3.0), "", r -> eq(r.get("projectile-force"), 2.0, "force"));
        run("projectile force never negative", "set projectile force to -5", c -> c.set("projectile-force", 3.0), "", r -> eq(r.get("projectile-force"), 0.0, "force"));
        run("projectile force outside shoot event errors", "set projectile force to 2", c -> {}, " ERR" + "[[t.sk] t.sk, line 2: There is no projectile force in this event]", null);
        run("changed force wins over the legacy force key", "set projectile force to 2\nout projectile force", c -> c.set("projectile-force", 3.0).set("force", 3.0), "2", null);

        // ---- hatching number
        run("hatching number reads", "out hatching number", c -> c.set("hatching-number", 4.0), "4", null);
        run("set hatching number to 0 (no hatch)", "set hatching number to 0", c -> c.set("hatching-number", 1.0), "", r -> eq(r.get("hatching-number"), 0.0, "number"));
        run("hatching number capped at 4", "set hatching number to 9", c -> c.set("hatching-number", 1.0), "", r -> eq(r.get("hatching-number"), 4.0, "number"));

        // ---- exploded blocks: removal is read back by the hook
        Supplier3 blocks = () -> new ArrayList<Object>(List.of("b1", "b2", "b3"));
        run("exploded blocks read", "out size of exploded blocks", c -> c.set("exploded-blocks", blocks.get()), "3", null);
        run("remove a block from exploded blocks", "remove \"b2\" from exploded blocks", c -> c.set("exploded-blocks", blocks.get()), "",
            r -> eq(new ArrayList<>((Collection<?>) r.get("exploded-blocks")), List.of("b1", "b3"), "blocks"));
        run("clear exploded blocks", "clear exploded blocks", c -> c.set("exploded-blocks", blocks.get()), "",
            r -> eq(r.get("exploded-blocks") == null ? List.of() : new ArrayList<>((Collection<?>) r.get("exploded-blocks")), List.of(), "blocks"));
        run("adding to exploded blocks is refused", "add \"x\" to exploded blocks", c -> c.set("exploded-blocks", blocks.get()),
            " ERR[[t.sk] t.sk, line 2: Blocks can only be removed from the exploded blocks, not added]", null);
        run("exploded blocks outside explosion errors", "clear exploded blocks", c -> {}, " ERR[[t.sk] t.sk, line 2: There are no exploded blocks in this event]", null);

        System.out.println(checks + " checks, " + fails + " failed");
        if (fails > 0) System.exit(1);
    }
    interface Supplier3 { ArrayList<Object> get(); }
}
