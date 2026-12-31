package dev.skfabric.mc;

import dev.skfabric.engine.*;

import java.util.List;
import java.util.Locale;

/** Script-side registration of the events fired by the build19 `Ev*Mixin` hooks. Not run in game. */
public final class EvGapEvents {
    private EvGapEvents() {}

    private static Syntax.Flt entityFilter(int argIndex, String key) {
        return a -> {
            if (a.length <= argIndex || a[argIndex] == null) return null;
            return c -> { Object o = c.get(key); return o != null && Mc.entityMatches(o, a[argIndex].all(c)); };
        };
    }
    private static Syntax.Flt keyFilter(String ctxKey) {
        return a -> a[0] == null ? null : c -> {
            Object want = a[0].one(c), have = c.get(ctxKey);
            return want != null && have != null && Types.str(want).toLowerCase(Locale.ROOT).replace(" ", "").contains(Types.str(have).toLowerCase(Locale.ROOT));
        };
    }

    public static void register() {
        Syntax.event("sign change", "[player] (chang[e]|edit)[ing] [a[n]] sign", null);
        Syntax.event("sign change", "sign (chang[e]|edit)[ing]", null);
        Syntax.event("unchecked sign change", "unchecked sign change", null);
        Syntax.event("entity knockback", "%entitydatas% knockback[ed] [by %-entitydatas%]", a -> c -> {
            Object e = c.get("entity"), by = c.get("attacker");
            return e != null && Mc.entityMatches(e, a[0].all(c)) && (a[1] == null || (by != null && Mc.entityMatches(by, a[1].all(c))));
        });
        Syntax.event("entity inside block", "entity inside block", null);
        Syntax.event("entity pathfind", "entity start[s] pathfinding", null);
        Syntax.event("entity pathfind", "[entity] [start[s]] pathfind[ing]", null);
        Syntax.event("gamemode change", "[player] game[ ]mode change [to %-gamemodes%]", keyFilter("gamemode"));
        Syntax.event("loot generate", "loot generat(e|ing)", null);
        Syntax.event("trade select", "trade select", null);
        Syntax.event("input key toggle", "([a[n]|player] input key|[player] %-inputkeys%) (toggle|toggling)", keyFilter("input-key"));
        Syntax.event("input key press", "([a[n]|player] input key|[player] %-inputkeys%) press[ing]", keyFilter("input-key"));
        Syntax.event("input key release", "([a[n]|player] input key|[player] %-inputkeys%) (release|releasing)", keyFilter("input-key"));
        Syntax.event("furnace fuel burn", "[furnace] fuel burn[ing] [of %-itemtypes%]", a -> a[0] == null ? null : c -> c.get("item") != null && Mc.itemMatches(c.get("item"), a[0].all(c)));
        Syntax.event("block explode", "block explode", null);
        Syntax.event("dialog click", "[player] dialog click[ed] [with id %-string%]", a -> a[0] == null ? null : c -> Types.str(a[0].one(c)).equals(String.valueOf(c.get("dialog-id"))));

        // build19 hooks (second group)
        Syntax.event("click unknown entity", "[player] click unknown entity", null);
        Syntax.event("click unknown entity", "[player] click unknown entity with main hand", a -> c -> "main".equals(c.get("hand")));
        Syntax.event("click unknown entity", "[player] click unknown entity with off hand", a -> c -> "off".equals(c.get("hand")));
        for (String side : new String[]{"left", "right"}) {
            String[] forms = {"[player] " + side + "[( |-)]click unknown entity", "[player] " + side + "[( |-)]click unknown entity with main hand", "[player] " + side + "[( |-)]click unknown entity with off hand"};
            Syntax.event(side + " click unknown entity", forms[0], null);
            Syntax.event(side + " click unknown entity", forms[1], a -> c -> "main".equals(c.get("hand")));
            Syntax.event(side + " click unknown entity", forms[2], a -> c -> "off".equals(c.get("hand")));
        }
        Syntax.event("tab complete", "[skbee] tab complete [(of|for) %-strings%]", a -> a[0] == null ? null : c -> { String cmd = String.valueOf(c.get("command")).replaceFirst("^/", "").split(" ")[0]; for (Object o : a[0].all(c)) if (cmd.equalsIgnoreCase(Types.str(o).replaceFirst("^/", ""))) return true; return false; });
        Syntax.event("unknown command", "(unknown|non-existent) command [execution]", null);
        Syntax.event("anvil prepare", "[skbee] anvil prepare", null);
        Syntax.event("furnace smelt", "[furnace] [ore] smelt[ed|ing] [of %-itemtypes%]", a -> a[0] == null ? null : c -> c.get("item") != null && Mc.itemMatches(c.get("item"), a[0].all(c)));
        Syntax.event("furnace smelt", "[furnace] smelt[ed|ing] of ore", null);
        Syntax.event("brew consume fuel", "brew[ing [stand]] consum(e|ing) fuel [of %-itemtypes%]", a -> a[0] == null ? null : c -> c.get("item") != null && Mc.itemMatches(c.get("item"), a[0].all(c)));
        Syntax.event("brew consume fuel", "brew[ing [stand]] fuel consumption [of %-itemtypes%]", a -> a[0] == null ? null : c -> c.get("item") != null && Mc.itemMatches(c.get("item"), a[0].all(c)));
        Syntax.event("furnace smelt start", "[furnace] smelt[ing] start [of %-itemtypes%]", a -> a[0] == null ? null : c -> c.get("item") != null && Mc.itemMatches(c.get("item"), a[0].all(c)));
        Syntax.event("furnace smelt start", "[furnace] start [of] smelt[ing] [[of] %-itemtypes%]", a -> a[0] == null ? null : c -> c.get("item") != null && Mc.itemMatches(c.get("item"), a[0].all(c)));
        Syntax.event("trade", "player purchase", null);
        Syntax.event("chat", "chat", null);
        Syntax.event("brew start", "brew[ing] start[ed|ing]", null);
        Syntax.event("player chunk send", "player chunk (send|load)", null);
        Syntax.event("player chunk unload", "player chunk unload", null);
        Syntax.event("game event", "[generic] game[ ]event [%-gameevent%]", a -> a[0] == null ? null : c -> Types.str(a[0].one(c)).toLowerCase(Locale.ROOT).replace(' ', '_').equals(String.valueOf(c.get("game-event"))));

        // third hook group
        Syntax.event("crafter craft", "crafter craft", null);
        Syntax.event("block interact", "block (interact|trample)", null);
        Syntax.event("moisture change", "moisture change", null);
        Syntax.event("world border finish change", "world[ ]border [bounds] finish chang(e|ing)", null);
        Syntax.event("villager acquire trade", "villager acquire trade", null);
        Syntax.event("connection validate login", "[async] [player] connection validate login", null);
        Syntax.event("connection validate config", "[async] [player] connection validate config[uration]", null);
        Syntax.event("connection validate login", "player connection validate login", null);
        Syntax.event("connection validate config", "player connection validate config[uration]", null);
        Syntax.event("connection validate config", "async player connection configure", null);
        Syntax.event("player velocity", "player velocity", null);
        Syntax.event("player velocity change", "player velocity change[d]", null);
        Syntax.event("world game rule change", "world[ ]game[ ]rule change", null);

        // fourth hook group
        Syntax.event("bucket catch", "bucket (catch[ing]|captur(e|ing)) [[of] %-entitydatas%]", entityFilter(0, "entity"));
        Syntax.event("entity place", "entity place", null);
        Syntax.event("player place entity", "player place entity", null);
        Syntax.event("entity spell cast", "[entity] spell cast", null);

        // aliases for events other hooks already fire
        Syntax.event("breed", "[entity] breed[ing] [of %-entitytypes%]", a -> a[0] == null ? null : c -> c.get("entity") != null && Mc.entityMatches(c.get("entity"), a[0].all(c)));
        Syntax.event("brew", "brew[ing] [complet(e[d]|ion)|finish[ed]] [(of|for) %-itemtypes/potioneffecttypes%]", null);
        Syntax.event("smelt", "furnace [item] extract[ion] [of %-itemtypes%]", a -> a[0] == null ? null : c -> c.get("item") != null && Mc.itemMatches(c.get("item"), a[0].all(c)));
        Syntax.event("spawn", "spawner spawn[ing] [of %entitydatas%]", a -> c -> c.get("entity") instanceof net.minecraft.world.entity.Entity e && e.entityTags().contains("skfabric_spawner") && (a[0] == null || Mc.entityMatches(e, a[0].all(c))));
        for (String[] k : new String[][]{{"toggle", "toggle|toggling"}, {"press", "press[ing]"}, {"release", "release|releasing"}}) {
            Syntax.event("input key " + k[0], "[player] (" + k[1] + ") of %-inputkeys%", keyFilter("input-key"));
            Syntax.event("input key " + k[0], "[player] (" + k[1] + ") of (a[n]|any) input key", null);
        }

        // `at 6:00 [in world]`: fires once per matching in-game time of day
        Syntax.event("at time", "at %time% [in %worlds%]", a -> c -> {
            Object t = a[0].one(c); long want;
            if (t instanceof Types.Timespan ts) want = ts.ticks(); else if (t instanceof Number n) want = n.longValue(); else return false;
            if (Math.floorMod(want, 24000L) != ((Number) c.get("daytime")).longValue()) return false;
            return a[1] == null || a[1].all(c).contains(c.get("world"));
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_LEVEL_TICK.register(w -> {
            if (!Bus.has("at time")) return;
            long t = Math.floorMod(w.getDefaultClockTime(), 24000L);
            Bus.fire("at time", c -> c.set("world", w).set("daytime", t));
        });

        // ---- remaining catalog event wordings
        Syntax.event("entities load", "entities [:un]load[ed]", null);
        Syntax.event("click unknown entity", "[player] click unknown entity [with (main|:off) hand]", null);
        for (String side : new String[]{"left", "right"})
            Syntax.event(side + " click unknown entity", "[player] " + side + "[( |-)]click unknown entity [with (main|:off) hand]", null);
        Syntax.event("damage", "damag(e|ing) [of %-entitydata%] (by|from) (block|%itemtypes/blockdatas%)", null);
        Syntax.event("spawn", "pre spawner spawn[ing] [of %entitydatas%]", a -> c -> c.get("entity") instanceof net.minecraft.world.entity.Entity e && e.entityTags().contains("skfabric_spawner") && (a[0] == null || Mc.entityMatches(e, a[0].all(c))));
        Syntax.event("spawn", "pre phantom spawn[ing]", a -> c -> c.get("entity") instanceof net.minecraft.world.entity.monster.Phantom);
        Syntax.event("block lock check", "block lock check", null);
        Syntax.event("entity change block", "entity change block", null);
        Syntax.event("entity lunge", "entity lunge", null);
        Syntax.event("experience orb merge", "(experience|[e]xp) orb merge", null);
        Syntax.event("spawn", "skeleton horse trap", a -> c -> c.get("entity") != null && c.get("entity").getClass().getSimpleName().equals("SkeletonHorse"));
        Syntax.event("player fail move", "player fail move", null);
        Syntax.event("shear", "player shear block", null);
        Syntax.event("player velocity change", "player velocity changed", null);
        Syntax.event("unleash", "[:player] [:un]leash[ing] [of %-entitydatas%]", a -> a.length == 0 || a[0] == null ? null : c -> c.get("entity") != null && Mc.entityMatches(c.get("entity"), a[0].all(c)));
        Syntax.event("at time", "at %time% [in] real time", null);
        Syntax.event("every", "every %timespan%", null);
        Syntax.event("every", "every %timespan% in [world[s]] %worlds%", null);
        Syntax.event("every", "every %timespan% async [in [world[s]] %-worlds%]", null);
        Syntax.event("every", "async every %timespan% [in [world[s]] %-worlds%]", null);
        Syntax.event("connection validate login", "[player] connection validate (:login|config[uration])", null);
        Syntax.event("connection validate login", "connection validate (:login|config[uration])", null);
        Syntax.event("input key toggle", "[player] (toggle|toggling|1:press[ing]|2:release|2:releasing) of %-inputkeys%", keyFilter("input-key"));
        Syntax.event("input key toggle", "[player] (toggle|toggling|1:press[ing]|2:release|2:releasing) of (a[n]|any) input key", null);
        Syntax.event("input key toggle", "([a[n]|player] input key) (toggle|toggling|1:press[ing]|2:release|2:releasing)", null);
        Syntax.event("input key toggle", "[player] %-inputkeys% (toggle|toggling|1:press[ing]|2:release|2:releasing)", keyFilter("input-key"));
        Syntax.event("at time", "at %times% [in] real time", null);
        Syntax.event("connection validate login", "player connection validate (:login|config[uration])", null);
    }
}
