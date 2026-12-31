package dev.skfabric.engine;

/** Pumpkin syntax event aliases backed by existing live event channels. */
public final class PumpkinEventAliases {
    private PumpkinEventAliases() {}

    /**
     * Pumpkin event aliases for event records whose runtime channel already has
     * a live Fabric hook. Filter-bearing catalog variants are intentionally not
     * registered here: silently ignoring their filter would be incorrect.
     */
    public static void register() {
        dev.skfabric.engine.Syntax.event("vehicle damage", "damag(e|ing) [a[n]] vehicle", null); // Pumpkin event record 453
        dev.skfabric.engine.Syntax.event("vehicle destroy", "destr(oy[ing]|uction of) [a[n]] vehicle", null); // Pumpkin event record 454
        dev.skfabric.engine.Syntax.event("mount", "mount[ing]", null); // Pumpkin event record 457
        dev.skfabric.engine.Syntax.event("dismount", "dismount[ing]", null); // Pumpkin event record 458
        dev.skfabric.engine.Syntax.event("target", "[entity] un[-]target", null); // Pumpkin event record 522
    }
}
