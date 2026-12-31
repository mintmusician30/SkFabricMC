package dev.skfabric.engine;

/**
 * Pumpkin catalog event records (Batch 8) whose live Fabric hook already exists in SkFabric.
 * Only unfiltered catalog variants are registered here; variants that carry a filter are
 * registered with a real filter in the Minecraft-facing batch, never with the filter ignored.
 */
public final class PumpkinBatch9EventAliases {
    private PumpkinBatch9EventAliases() {}
    public static void register() {
        Syntax.event("first join", "first (join|login)", null);
        Syntax.event("block physics", "[block] physics", null);
        Syntax.event("piston extend", "piston extend[ing]", null);
        Syntax.event("piston retract", "piston retract[ing]", null);
        Syntax.event("block spread", "spread[ing]", null);
        Syntax.event("chunk load", "chunk load[ing]", null);
        Syntax.event("chunk unload", "chunk unload[ing]", null);
        Syntax.event("combust", "combust[ing]", null);
        Syntax.event("explosion", "explo(d(e|ing)|sion)", null);
        Syntax.event("tame", "[entity] tam(e|ing)", null);
        Syntax.event("explosion prime", "explosion prime", null);
        Syntax.event("food change", "(food|hunger) (level|met(er|re)|bar) chang(e|ing)", null);
        Syntax.event("leaves decay", "leaves decay[ing]", null);
        Syntax.event("bed enter", "bed enter[ing]", null);
        Syntax.event("bed enter", "[player] enter[ing] [a[n]] bed", null);
        Syntax.event("bed leave", "bed leav(e|ing)", null);
        Syntax.event("bed leave", "[player] leav(e|ing) [a[n]] bed", null);
        Syntax.event("bucket empty", "bucket empty[ing]", null);
        Syntax.event("bucket empty", "[player] empty[ing] [a[n]] bucket", null);
        Syntax.event("bucket fill", "bucket fill[ing]", null);
        Syntax.event("bucket fill", "[player] fill[ing] [a[n]] bucket", null);
        Syntax.event("item break", "[player] tool break[ing]", null);
        Syntax.event("item break", "[player] break[ing] (a[n]|the|) tool", null);
        Syntax.event("join", "[player] (login|logging in|join[ing])", null);
        Syntax.event("kick", "[player] (kick|being kicked)", null);
        Syntax.event("quit", "(quit[ting]|disconnect[ing]|log[ ]out|logging out|leav(e|ing))", null);
        Syntax.event("respawn", "[player] respawn[ing]", null);
        Syntax.event("toggle sneak", "[player] toggl(e|ing) sneak", null);
        Syntax.event("toggle sneak", "[player] sneak toggl(e|ing)", null);
        Syntax.event("toggle sprint", "[player] toggl(e|ing) sprint", null);
        Syntax.event("toggle sprint", "[player] sprint toggl(e|ing)", null);
        Syntax.event("projectile hit", "projectile hit", null);
        Syntax.event("shoot", "[projectile] (shoot|launch)", null);
        Syntax.event("vehicle damage", "vehicle damage", null);
        Syntax.event("vehicle destroy", "vehicle destroy", null);
        Syntax.event("vehicle enter", "vehicle enter", null);
        Syntax.event("vehicle enter", "enter[ing] [a[n]] vehicle", null);
        Syntax.event("vehicle exit", "vehicle exit", null);
        Syntax.event("vehicle exit", "exit[ing] [a[n]] vehicle", null);
        Syntax.event("inventory open", "inventory open[ed]", null);
        Syntax.event("inventory close", "inventory clos(ing|e[d])", null);
        Syntax.event("toggle flight", "[player] flight toggl(e|ing)", null);
        Syntax.event("toggle flight", "[player] toggl(e|ing) flight", null);
        Syntax.event("jump", "[player] jump[ing]", null);
        Syntax.event("swap hands", "swap[ping of] [(hand|held)] item[s]", null);
        Syntax.event("server list ping", "server [list] ping", null);
        Syntax.event("fertilize", "[block] fertilize", null);
        Syntax.event("item mend", "item mend[ing]", null);
        Syntax.event("anvil prepare", "anvil prepar(e|ing)", null);
        Syntax.event("inventory drag", "inventory drag[ging]", null);
        Syntax.event("inventory item move", "inventory item (move|transport)", null);
        Syntax.event("inventory item move", "inventory (mov(e|ing)|transport[ing]) [a[n]] item", null);
        Syntax.event("world change", "[player] world chang(ing|e[d])", null);
        Syntax.event("xp change", "[player] (level progress|[e]xp|experience) (change|update)", null);
        Syntax.event("block burn", "[block] burn[ing]", null);
        Syntax.event("block fade", "[block] fad(e|ing)", null);
        Syntax.event("block grow", "(plant|crop|block) grow[(th|ing)]", null);
        Syntax.event("fluid flow", "[block] flow[ing]", null);
        Syntax.event("heal", "heal[ing]", null);
    }
}
