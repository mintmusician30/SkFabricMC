package dev.skfabric;

import dev.skfabric.engine.PumpkinEventAliases;
import dev.skfabric.engine.Syntax;

/** Verifies the new, non-duplicate syntax set aliases against the existing live event channels. */
public final class PumpkinEventAliasesTest {
    public static void main(String[] args) {
        PumpkinEventAliases.register();
        check("vehicle damage", "damaging a vehicle");
        check("vehicle destroy", "destruction of a vehicle");
        check("mount", "mounting");
        check("dismount", "dismounting");
        check("target", "entity untarget");
        System.out.println("PumpkinEventAliasesTest: 5 new alias checks passed");
    }

    private static void check(String expected, String input) {
        Syntax.EvHit hit = Syntax.matchEvent(input);
        if (hit == null || !expected.equals(hit.name()))
            throw new AssertionError("Expected event '" + expected + "' for '" + input + "' but got " + (hit == null ? "none" : hit.name()));
    }
}
