package dev.skfabric;

import dev.skfabric.engine.PumpkinBatch9EventAliases;
import dev.skfabric.engine.Syntax;

/** Each alias input must resolve to the intended live event channel. */
public final class PumpkinBatch9EventAliasesTest {
    public static void main(String[] args) {
        PumpkinBatch9EventAliases.register();
        String[][] cases = {
            {"first join", "first login"},
            {"block physics", "block physics"},
            {"piston extend", "piston extending"},
            {"piston retract", "piston retracting"},
            {"block spread", "spreading"},
            {"chunk load", "chunk loading"},
            {"chunk unload", "chunk unloading"},
            {"combust", "combusting"},
            {"explosion", "exploding"},
            {"tame", "entity taming"},
            {"explosion prime", "explosion prime"},
            {"food change", "hunger bar changing"},
            {"leaves decay", "leaves decaying"},
            {"bed enter", "bed entering"},
            {"bed enter", "player entering a bed"},
            {"bed leave", "bed leaving"},
            {"bed leave", "player leaving a bed"},
            {"bucket empty", "bucket emptying"},
            {"bucket empty", "player emptying a bucket"},
            {"bucket fill", "bucket filling"},
            {"bucket fill", "player filling a bucket"},
            {"item break", "player tool breaking"},
            {"item break", "player breaking a tool"},
            {"join", "player logging in"},
            {"kick", "player being kicked"},
            {"quit", "logging out"},
            {"respawn", "player respawning"},
            {"toggle sneak", "player toggling sneak"},
            {"toggle sneak", "player sneak toggle"},
            {"toggle sprint", "player toggling sprint"},
            {"toggle sprint", "player sprint toggling"},
            {"projectile hit", "projectile hit"},
            {"shoot", "projectile launch"},
            {"vehicle damage", "vehicle damage"},
            {"vehicle destroy", "vehicle destroy"},
            {"vehicle enter", "vehicle enter"},
            {"vehicle enter", "entering a vehicle"},
            {"vehicle exit", "vehicle exit"},
            {"vehicle exit", "exiting a vehicle"},
            {"inventory open", "inventory opened"},
            {"inventory close", "inventory closing"},
            {"toggle flight", "player flight toggling"},
            {"toggle flight", "player toggling flight"},
            {"jump", "player jumping"},
            {"swap hands", "swapping of held items"},
            {"server list ping", "server ping"},
            {"fertilize", "block fertilize"},
            {"item mend", "item mending"},
            {"anvil prepare", "anvil preparing"},
            {"inventory drag", "inventory dragging"},
            {"inventory item move", "inventory item transport"},
            {"inventory item move", "inventory moving an item"},
            {"world change", "player world changed"},
            {"xp change", "player xp update"},
            {"block burn", "block burning"},
            {"block fade", "block fading"},
            {"block grow", "crop growth"},
            {"fluid flow", "block flowing"},
            {"heal", "healing"}
        };
        for (String[] c : cases) {
            Syntax.EvHit hit = Syntax.matchEvent(c[1]);
            if (hit == null || !c[0].equals(hit.name()))
                throw new AssertionError("Expected event '" + c[0] + "' for '" + c[1] + "' but got " + (hit == null ? "none" : hit.name()));
        }
        System.out.println("PumpkinBatch9EventAliasesTest: " + cases.length + " alias checks passed");
    }
}
