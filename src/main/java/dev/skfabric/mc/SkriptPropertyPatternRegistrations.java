package dev.skfabric.mc;

import dev.skfabric.engine.*;

import java.util.*;

import static dev.skfabric.engine.Syntax.exprDetailed;

/**
 * Explicit registrations for Skript property syntax patterns. Each entry reads through the same {@link Props}
 * getters used by the dynamic property parser. Entries are generated only where a matching property key exists;
 * the keys are tried from most specific to least specific. Registered near the end so direct patterns win.
 */
public final class SkriptPropertyPatternRegistrations {
    private SkriptPropertyPatternRegistrations() {}

    private static String propName(String src) {
        String s = src.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("the ")) s = s.substring(4).trim();
        int of = s.lastIndexOf(" of ");
        if (of > 0) s = s.substring(0, of).trim();
        else {
            int poss = s.lastIndexOf("'s ");
            if (poss >= 0) s = s.substring(poss + 3).trim();
            else {
                int poss2 = s.lastIndexOf("' ");
                if (poss2 >= 0) s = s.substring(poss2 + 2).trim();
            }
        }
        if (s.startsWith("the ")) s = s.substring(4).trim();
        return s.trim();
    }

    private static void reg(String pattern, int target, String... keys) {
        exprDetailed(pattern, (a, source) -> {
            Expr t = target < a.length ? a[target] : null;
            String runtimeKey = propName(source);
            List<String> tryKeys = new ArrayList<>();
            if (Props.find(runtimeKey) != null) tryKeys.add(runtimeKey);
            for (String k : keys) if (!tryKeys.contains(k)) tryKeys.add(k);
            return new Expr() {
                public boolean changeable() {
                    for (String k : tryKeys) { Props.Def d = Props.find(k); if (d != null && d.set() != null) return true; }
                    return false;
                }
                public List<Object> all(Ctx c) {
                    List<Object> out = new ArrayList<>();
                    if (t == null) return out;
                    for (Object o : t.all(c)) {
                        for (String k : tryKeys) {
                            Props.Def d = Props.find(k);
                            if (d == null) continue;
                            Object v;
                            try { v = d.get().apply(o); } catch (RuntimeException e) { continue; }
                            if (v == null) continue;
                            if (v instanceof Iterable<?> it && !(v instanceof net.minecraft.world.Container)) { for (Object x : it) if (x != null) out.add(x); }
                            else out.add(v);
                            break;
                        }
                    }
                    return out;
                }
                public void change(Ctx c, Mode m, List<Object> v) {
                    if (t == null) return;
                    for (Object o : t.all(c)) {
                        boolean done = false;
                        for (String k : tryKeys) {
                            Props.Def d = Props.find(k);
                            if (d == null || d.set() == null) continue;
                            switch (m) {
                                case SET -> d.set().accept(o, v.isEmpty() ? null : v.get(0));
                                case DELETE -> d.set().accept(o, null);
                                case ADD -> { Object cur = d.get().apply(o); for (Object x : v) cur = Types.add(cur, x); d.set().accept(o, cur); }
                                case REMOVE -> { Object cur = d.get().apply(o); for (Object x : v) cur = Types.sub(cur, x); d.set().accept(o, cur); }
                            }
                            done = true;
                            break;
                        }
                        if (!done) throw new SkriptException("This can't be changed");
                    }
                }
            };
        });
    }

    private static void safeReg(String pattern, int target, String... keys) {
        try { reg(pattern, target, keys); }
        catch (RuntimeException ignored) { /* pattern shape not accepted by the regex compiler; skip this alias */ }
    }

    public static void register() {
        safeReg("[the] [max:max[imum]] honey level of %blocks%", 0, "honey level", "level");
        safeReg("%blocks%'[s] [max:max[imum]] honey level", 0, "honey level", "level");
        safeReg("[the] sea level of %worlds%", 0, "sea level", "level");
        safeReg("%worlds%'[s] sea level", 0, "sea level", "level");
        safeReg("[the] portal cooldown of %entities%", 0, "portal cooldown");
        safeReg("%entities%'[s] portal cooldown", 0, "portal cooldown");
        safeReg("[the] squared length[s] of %vectors%", 0, "squared length", "length");
        safeReg("%vectors%'[s] squared length[s]", 0, "squared length", "length");
        safeReg("[the] debug info[rmation] of %objects%", 0, "debug info");
        safeReg("%objects%'[s] debug info[rmation]", 0, "debug info");
        safeReg("[the] max[imum] freeze time of %entities%", 0, "freeze time", "time");
        safeReg("%entities%'[s] max[imum] freeze time", 0, "freeze time", "time");
        safeReg("[the] [last] death location[s] of %offlineplayers%", 0, "last death location", "death location", "location");
        safeReg("%offlineplayers%'[s] [last] death location[s]", 0, "last death location", "death location", "location");
        safeReg("[the] glowing of %entities%", 0, "glowing");
        safeReg("%entities%'[s] glowing", 0, "glowing");
        safeReg("[the] redstone power of %blocks%", 0, "redstone power");
        safeReg("%blocks%'[s] redstone power", 0, "redstone power");
        safeReg("[the] ender[ ]chest[s] of %players%", 0, "ender chest");
        safeReg("[the] remaining air of %livingentities%", 0, "remaining air", "remaining");
        safeReg("%livingentities%'[s] remaining air", 0, "remaining air", "remaining");
        safeReg("[the] [command[ ]block] command of %blocks/entities%", 0, "command block command", "command");
        safeReg("%blocks/entities%'[s] [command[ ]block] command", 0, "command block command", "command");
        safeReg("[the] freeze time of %entities%", 0, "freeze time", "time");
        safeReg("%entities%'[s] freeze time", 0, "freeze time", "time");
        safeReg("[the] item flags of %itemtypes%", 0, "item flags");
        safeReg("%itemtypes%'[s] item flags", 0, "item flags");
        safeReg("[the] [total] experience of %entities%", 0, "total experience", "experience");
        safeReg("%entities%'[s] [total] experience", 0, "total experience", "experience");
        safeReg("[the] skull of %offlineplayers%", 0, "skull");
        safeReg("%offlineplayers%'[s] skull", 0, "skull");
        safeReg("[the] beacon [effect] range of %blocks%", 0, "beacon effect range");
        safeReg("%blocks%'[s] beacon [effect] range", 0, "beacon effect range");
        safeReg("[the] ping of %players%", 0, "ping");
        safeReg("%players%'[s] ping", 0, "ping");
        safeReg("[the] gravity of %entities%", 0, "gravity");
        safeReg("%entities%'[s] gravity", 0, "gravity");
        safeReg("[the] villager type of %livingentities%", 0, "villager type", "type");
        safeReg("%livingentities%'[s] villager type", 0, "villager type", "type");
        safeReg("[the] leash holder[s] of %entities%", 0, "leash holder");
        safeReg("%entities%'[s] leash holder[s]", 0, "leash holder");
        safeReg("[the] pick[ ]up delay of %entities%", 0, "pick up delay");
        safeReg("%entities%'[s] pick[ ]up delay", 0, "pick up delay");
        safeReg("[the] temperature[s] of %blocks%", 0, "temperature");
        safeReg("%blocks%'[s] temperature[s]", 0, "temperature");
        safeReg("[the] [minecart] derailed velocity of %entities%", 0, "velocity");
        safeReg("%entities%'[s] [minecart] derailed velocity", 0, "velocity");
        safeReg("[the] block[ ]data of %blocks/displays/entities%", 0, "block data");
        safeReg("%blocks/displays/entities%'[s] block[ ]data", 0, "block data");
        safeReg("[the] exhaustion of %players%", 0, "exhaustion");
        safeReg("%players%'[s] exhaustion", 0, "exhaustion");
        safeReg("[the] client view distance[s] of %players%", 0, "client view distance", "view distance");
        safeReg("%players%'[s] client view distance[s]", 0, "client view distance", "view distance");
        safeReg("[the] saturation of %players%", 0, "saturation");
        safeReg("%players%'[s] saturation", 0, "saturation");
        safeReg("%strings%'[s] length", 0, "length");
        safeReg("[the] uuid[s] of %offlineplayers/worlds/entities%", 0, "uuid");
        safeReg("%offlineplayers/worlds/entities%'[s] uuid[s]", 0, "uuid");
        safeReg("[the] altitude[s] of %locations%", 0, "altitude");
        safeReg("%locations%'[s] altitude[s]", 0, "altitude");
        safeReg("[the] last damage of %livingentities%", 0, "last damage", "damage");
        safeReg("%livingentities%'[s] last damage", 0, "last damage", "damage");
        safeReg("[the] compass target of %players%", 0, "compass target");
        safeReg("%players%'[s] compass target", 0, "compass target");
        safeReg("[the] view distance[s] of %players/worlds%", 0, "view distance");
        safeReg("%players/worlds%'[s] view distance[s]", 0, "view distance");
        safeReg("[the] [minecart] flying velocity of %entities%", 0, "velocity");
        safeReg("%entities%'[s] [minecart] flying velocity", 0, "velocity");
        safeReg("[the] max[imum] stack[[ ]size] of %itemtypes/inventories%", 0, "stack size", "size");
        safeReg("%itemtypes/inventories%'[s] max[imum] stack[[ ]size]", 0, "stack size", "size");
        safeReg("[the] exact item[s] of %blocks%", 0, "exact item");
        safeReg("%blocks%'[s] exact item[s]", 0, "exact item");
        safeReg("[the] last attacker of %entity%", 0, "last attacker");
        safeReg("%entity%'[s] last attacker", 0, "last attacker");
        safeReg("[the] max[imum] health of %livingentities%", 0, "health");
        safeReg("%livingentities%'[s] max[imum] health", 0, "health");
        safeReg("[the] beacon tier of %blocks%", 0, "beacon tier");
        safeReg("%blocks%'[s] beacon tier", 0, "beacon tier");
        safeReg("[the] [world] environment of %worlds%", 0, "world environment", "environment", "world");
        safeReg("%worlds%'[s] [world] environment", 0, "world environment", "environment", "world");
        safeReg("[the] ring[ing] time of %block%", 0, "time");
        safeReg("%block%'[s] ring[ing] time", 0, "time");
        safeReg("[the] arrow pierce level of %projectiles%", 0, "arrow pierce level", "level");
        safeReg("%projectiles%'[s] arrow pierce level", 0, "arrow pierce level", "level");
        safeReg("[the] most angered entity of %livingentities%", 0, "most angered entity");
        safeReg("%livingentities%'[s] most angered entity", 0, "most angered entity");
        safeReg("[the] villager profession of %livingentities%", 0, "villager profession");
        safeReg("%livingentities%'[s] villager profession", 0, "villager profession");
        safeReg("%itemstacks/itemtypes/slots/blocks%'[s] banner pattern[s]", 0, "banner pattern");
        safeReg("[the] level progress of %players%", 0, "level progress", "level");
        safeReg("%players%'[s] level progress", 0, "level progress", "level");
        safeReg("[the] entity size of %livingentities%", 0, "entity size", "size");
        safeReg("%livingentities%'[s] entity size", 0, "entity size", "size");
        safeReg("[the] unix date of %numbers%", 0, "unix date");
        safeReg("%numbers%'[s] unix date", 0, "unix date");
        safeReg("[the] [block] hardness of %itemtypes%", 0, "block hardness", "hardness");
        safeReg("%itemtypes%'[s] [block] hardness", 0, "block hardness", "hardness");
        safeReg("[the] attack cooldown of %players%", 0, "attack cooldown");
        safeReg("%players%'[s] attack cooldown", 0, "attack cooldown");
        safeReg("[the] health of %livingentities%", 0, "health");
        safeReg("%livingentities%'[s] health", 0, "health");
        safeReg("[the] spawn egg entity of %itemstacks/itemtypes/slots%", 0, "spawn egg entity", "spawn egg");
        safeReg("%itemstacks/itemtypes/slots%'[s] spawn egg entity", 0, "spawn egg entity", "spawn egg");
        safeReg("[the] [max:max[imum]] [stored] entity count of %blocks%", 0, "stored entity count");
        safeReg("%blocks%'[s] [max:max[imum]] [stored] entity count", 0, "stored entity count");
        safeReg("[the] protocol version of %players%", 0, "protocol version");
        safeReg("%players%'[s] protocol version", 0, "protocol version");
        safeReg("%entitydatas/itemtypes/inventories/potioneffects/blockdatas/enchantmenttypes%'[s] type", 0, "type");
        safeReg("[the] arrow knockback strength of %projectiles%", 0, "arrow knockback strength");
        safeReg("%projectiles%'[s] arrow knockback strength", 0, "arrow knockback strength");
        safeReg("[the] [custom] model data of %itemtypes%", 0, "custom model data", "model data");
        safeReg("%itemtypes%'[s] [custom] model data", 0, "custom model data", "model data");
        safeReg("[the] cursor slot of %players%", 0, "cursor slot");
        safeReg("%players%'[s] cursor slot", 0, "cursor slot");
        safeReg("%dates%'[s] unix timestamp", 0, "unix timestamp");
        safeReg("[the] visibility of %entities%", 0, "visibility");
        safeReg("%entities%'[s] visibility", 0, "visibility");
        safeReg("[the] origin[ location] of %entities%", 0, "location");
        safeReg("%entities%'[s] origin[ location]", 0, "location");
        safeReg("[the] spawn egg of %entities/entitydatas%", 0, "spawn egg");
        safeReg("%entities/entitydatas%'[s] spawn egg", 0, "spawn egg");
        safeReg("[the] waypoint color of %livingentities%", 0, "color");
        safeReg("%livingentities%'[s] waypoint color", 0, "color");
        safeReg("[the] [:full] world time of %worlds%", 0, "full world time", "world", "time");
        safeReg("%worlds%'[s] [:full] world time", 0, "full world time", "world", "time");
        safeReg("[the] inhabited time of %chunks%", 0, "inhabited time", "time");
        safeReg("%chunks%'[s] inhabited time", 0, "inhabited time", "time");
        safeReg("[the] world auto[ ]save of %worlds%", 0, "world auto save", "world");
        safeReg("%worlds%'[s] world auto[ ]save", 0, "world auto save", "world");
        safeReg("[the] player list order of %players%", 0, "player list order");
        safeReg("%players%'[s] player list order", 0, "player list order");
        safeReg("[the] health scale of %players%", 0, "health");
        safeReg("%players%'[s] health scale", 0, "health");
        safeReg("[the] armor trim of %itemtypes%", 0, "armor trim");
        safeReg("%itemtypes%'[s] armor trim", 0, "armor trim");
        safeReg("[the] mob awareness of %entities%", 0, "mob awareness");
        safeReg("%entities%'[s] mob awareness", 0, "mob awareness");
        safeReg("[the] client brand of %players%", 0, "client brand");
        safeReg("%players%'[s] client brand", 0, "client brand");
        safeReg("path [points] of %livingentities%", 0, "path points", "path");
        safeReg("[the] enchantment level of %enchantmenttypes%", 0, "enchantment level", "enchantment", "level");
        safeReg("%enchantmenttypes%'[s] enchantment level", 0, "enchantment level", "enchantment", "level");
        safeReg("[the] suspicious item of %blocks%", 0, "suspicious item");
        safeReg("%blocks%'[s] suspicious item", 0, "suspicious item");
        safeReg("[the] [:fixed] pose of %entities%", 0, "fixed pose", "pose");
        safeReg("%entities%'[s] [:fixed] pose", 0, "fixed pose", "pose");
        safeReg("[the] [chunk] load level of %chunks%", 0, "level");
        safeReg("%chunks%'[s] [chunk] load level", 0, "level");
        safeReg("[the] potion type of %itemstacks/itemtypes/slots%", 0, "potion type", "type");
        safeReg("%itemstacks/itemtypes/slots%'[s] potion type", 0, "potion type", "type");
        safeReg("%entities%'[s] minecraft entity type", 0, "minecraft entity type", "type");
        safeReg("[the] translation key[s] of %objects%", 0, "translation key");
        safeReg("%objects%'[s] translation key[s]", 0, "translation key");
        safeReg("[the] enchantment of %enchantmenttypes%", 0, "enchantment");
        safeReg("%enchantmenttypes%'[s] enchantment", 0, "enchantment");
        safeReg("damage resistant [component] of %itemstacks/itemtypes/slots%", 0, "damage resistant component", "damage resistant", "damage");
        safeReg("repairable [component] items of %itemstacks/itemtypes/slots%", 0, "repairable component items", "repairable");
        safeReg("repairable [component] tag of %itemstacks/slots%", 0, "repairable");
        safeReg("[the] damage type [component] of %itemstacks/itemtypes/slots%", 0, "damage type", "damage", "type");
        safeReg("%itemstacks/itemtypes/slots%'[s] damage type [component]", 0, "damage type", "damage", "type");
        safeReg("[the] use remainder [component] of %itemstacks/itemtypes/slots%", 0, "use remainder component", "use remainder");
        safeReg("%itemstacks/itemtypes/slots%'[s] use remainder [component]", 0, "use remainder component", "use remainder");
        safeReg("[the] last placed location of %structuretemplates%", 0, "location");
        safeReg("%structuretemplates%'[s] last placed location", 0, "location");
        safeReg("structure size of %structuretemplates%", 0, "structure size", "size");
        safeReg("[the] component [item] lore of %itemstack/itemtype/slot%", 0, "component item lore", "lore");
        safeReg("%itemstack/itemtype/slot%'[s] component [item] lore", 0, "component item lore", "lore");
        safeReg("[the] component [custom] block name of %block%", 0, "component custom block name", "name");
        safeReg("%block%'[s] component [custom] block name", 0, "component custom block name", "name");
        safeReg("[the] display [text] component of %displays%", 0, "display text component", "display text");
        safeReg("%displays%'[s] display [text] component", 0, "display text component", "display text");
        safeReg("[the] [component] effective name of %itemstacks%", 0, "component effective name", "effective name", "name");
        safeReg("%itemstacks%'[s] [component] effective name", 0, "component effective name", "effective name", "name");
        safeReg("[the] serialized json string of %textcomps%", 0, "serialized json string", "json string");
        safeReg("%textcomps%'[s] serialized json string", 0, "serialized json string", "json string");
        safeReg("[:component] custom score name of %entities/strings% for %objective%", 1, "name");
        safeReg("[the] hover event of %textcomps%", 0, "hover event");
        safeReg("%textcomps%'[s] hover event", 0, "hover event");
        safeReg("[the] click event of %textcomps%", 0, "click event");
        safeReg("%textcomps%'[s] click event", 0, "click event");
        safeReg("[the] [fish] hook[ed] state of %entities%", 0, "fish hook");
        safeReg("%entities%'[s] [fish] hook[ed] state", 0, "fish hook");
        safeReg("[the] hooked entity of %entities%", 0, "hooked entity");
        safeReg("%entities%'[s] hooked entity", 0, "hooked entity");
        safeReg("[the] puff state of %entities%", 0, "puff state");
        safeReg("%entities%'[s] puff state", 0, "puff state");
        safeReg("[the] nbt tags of %nbtcompound%", 0, "nbt tags");
        safeReg("%nbtcompound%'[s] nbt tags", 0, "nbt tags");
        safeReg("[the] team color of %teams%", 0, "team color", "color");
        safeReg("%teams%'[s] team color", 0, "team color", "color");
        safeReg("[boss[ ]]bar players of %bossbar%", 0, "boss bar players", "bar players");
        safeReg("[boss[ ]]bar style of %bossbar%", 0, "boss bar style", "bar style");
        safeReg("[boss[ ]]bar title of %bossbar%", 0, "boss bar title", "bar title");
        safeReg("[boss[ ]]bar progress of %bossbar%", 0, "boss bar progress", "bar progress");
        safeReg("[boss[ ]]bar visibility of %bossbar%", 0, "boss bar visibility", "bar visibility", "visibility");
        safeReg("[the] (brushable|buried) item of %blocks%", 0, "buried item");
        safeReg("%blocks%'[s] (brushable|buried) item", 0, "buried item");
        safeReg("[the] resonat(e|ing) time of %block%", 0, "time");
        safeReg("%block%'[s] resonat(e|ing) time", 0, "time");
        safeReg("%strings%'[s] [unicode|character] code([ ]point| position)", 0, "character code point", "character code", "code point", "position");
        safeReg("[the] (head|eye[s]) [location[s]] of %livingentities%", 0, "location", "head");
        safeReg("%livingentities%'[s] (head|eye[s]) [location[s]]", 0, "location", "head");
        safeReg("[the] villager (level|:experience) of %livingentities%", 0, "villager level", "experience", "level");
        safeReg("%livingentities%'[s] villager (level|:experience)", 0, "villager level", "experience", "level");
        safeReg("[the] (raised|active) (tool|item|weapon) of %livingentities%", 0, "active tool");
        safeReg("%livingentities%'[s] (raised|active) (tool|item|weapon)", 0, "active tool");
        safeReg("[the] (ai|artificial intelligence) of %livingentities%", 0, "artificial intelligence", "ai");
        safeReg("%livingentities%'[s] (ai|artificial intelligence)", 0, "artificial intelligence", "ai");
        safeReg("[the] (time played|play[ ]time) of %offlineplayers%", 0, "time played", "play time", "time");
        safeReg("%offlineplayers%'[s] (time played|play[ ]time)", 0, "time played", "play time", "time");
        safeReg("[the] max[imum] [item] us(e|age) (time|duration) of %itemstacks%", 0, "time", "age");
        safeReg("%itemstacks%'[s] max[imum] [item] us(e|age) (time|duration)", 0, "time", "age");
        safeReg("[the] [(safe:(safe|valid)|(unsafe|invalid))] bed[s] [location[s]] of %offlineplayers%", 0, "location");
        safeReg("%offlineplayers%'[s] [(safe:(safe|valid)|(unsafe|invalid))] bed[s] [location[s]]", 0, "location");
        safeReg("[the] anvil [inventory] (rename|text) input of %inventories%", 0, "inventory");
        safeReg("%inventories%'[s] anvil [inventory] (rename|text) input", 0, "inventory");
        safeReg("[the] (invulnerability|invincibility|no damage) tick[s] of %livingentities%", 0, "damage");
        safeReg("%livingentities%'[s] (invulnerability|invincibility|no damage) tick[s]", 0, "damage");
        safeReg("[the] carr(ied|ying) block[[ ]data] of %livingentities%", 0, "block data");
        safeReg("%livingentities%'[s] carr(ied|ying) block[[ ]data]", 0, "block data");
        safeReg("[the] time (alive|lived) of %entities%", 0, "time alive", "time");
        safeReg("%entities%'[s] time (alive|lived)", 0, "time alive", "time");
        safeReg("[the] inventor(y|ies) of %inventoryholders/itemtypes%", 0, "y");
        safeReg("%inventoryholders/itemtypes%'[s] inventor(y|ies)", 0, "y");
        safeReg("[the] (:primary|secondary) [beacon] effect of %blocks%", 0, "secondary beacon effect");
        safeReg("%blocks%'[s] (:primary|secondary) [beacon] effect", 0, "secondary beacon effect");
        safeReg("[the] (:main|hidden) gene[s] of %livingentities%", 0, "hidden gene");
        safeReg("%livingentities%'[s] (:main|hidden) gene[s]", 0, "hidden gene");
        safeReg("[the] last damage (cause|reason|type) of %livingentities%", 0, "last damage cause", "last damage", "damage", "type");
        safeReg("%livingentities%'[s] last damage (cause|reason|type)", 0, "last damage cause", "last damage", "damage", "type");
        safeReg("%players%'[s] [xp|exp[erience]] level", 0, "level", "xp");
        safeReg("[the] velocit(y|ies) of %entities/directionalparticles%", 0, "y");
        safeReg("%entities/directionalparticles%'[s] velocit(y|ies)", 0, "y");
        safeReg("[the] (gliding|glider) [state] of %livingentities%", 0, "glider state", "gliding", "glider");
        safeReg("%livingentities%'[s] (gliding|glider) [state]", 0, "glider state", "gliding", "glider");
        safeReg("[the] (:yaw|pitch) of %entities/locations/vectors%", 0, "pitch", "yaw");
        safeReg("%entities/locations/vectors%'[s] (:yaw|pitch)", 0, "pitch", "yaw");
        safeReg("[the] max[imum] minecart (speed|velocity) of %entities%", 0, "velocity");
        safeReg("%entities%'[s] max[imum] minecart (speed|velocity)", 0, "velocity");
        safeReg("[the] (0¦walk[ing]|1¦fl(y[ing]|ight))[( |-)]speed of %players%", 0, "y");
        safeReg("%players%'[s] (0¦walk[ing]|1¦fl(y[ing]|ight))[( |-)]speed", 0, "y");
        safeReg("[the] fl(y[ing]|ight) (mode|state) of %players%", 0, "y");
        safeReg("%players%'[s] fl(y[ing]|ight) (mode|state)", 0, "y");
        safeReg("[the] humidit(y|ies) of %blocks%", 0, "y");
        safeReg("%blocks%'[s] humidit(y|ies)", 0, "y");
        safeReg("[the] (head|skull) owner of %slots/itemtypes/itemstacks/blocks%", 0, "skull owner", "skull", "head");
        safeReg("%slots/itemtypes/itemstacks/blocks%'[s] (head|skull) owner", 0, "skull owner", "skull", "head");
        safeReg("[the] explosive (yield|radius|size|power) of %entities%", 0, "explosive yield", "size");
        safeReg("%entities%'[s] explosive (yield|radius|size|power)", 0, "explosive yield", "size");
        safeReg("[the] max[imum] (durabilit(y|ies)|damage) of %itemtypes/itemstacks/slots%", 0, "damage", "y");
        safeReg("%itemtypes/itemstacks/slots%'[s] max[imum] (durabilit(y|ies)|damage)", 0, "damage", "y");
        safeReg("[the] [([current:currently] selected|current:current)] hotbar slot[s] of %players%", 0, "current hotbar slot", "hotbar slot");
        safeReg("%players%'[s] [([current:currently] selected|current:current)] hotbar slot[s]", 0, "current hotbar slot", "hotbar slot");
        safeReg("[the] (experience|[e]xp) [pickup|collection] cooldown of %players%", 0, "experience", "xp");
        safeReg("%players%'[s] (experience|[e]xp) [pickup|collection] cooldown", 0, "experience", "xp");
        safeReg("[the] (projectile|arrow) critical (state|ability|mode) of %projectiles%", 0, "arrow critical state");
        safeReg("%projectiles%'[s] (projectile|arrow) critical (state|ability|mode)", 0, "arrow critical state");
        safeReg("[all [[of] the]|the] banner pattern[s] of %itemstacks/itemtypes/slots/blocks%", 0, "banner pattern");
        safeReg("[the] (middle|center) [point] of %location%", 0, "center point", "center", "middle");
        safeReg("%location%'[s] (middle|center) [point]", 0, "center point", "center", "middle");
        safeReg("[the] [elapsed|:remaining] (item|tool) us[ag]e time of %livingentities%", 0, "remaining", "time");
        safeReg("%livingentities%'[s] [elapsed|:remaining] (item|tool) us[ag]e time", 0, "remaining", "time");
        safeReg("[the] (duplicat(e|ing|ion)|clon(e|ing)) cool[ ]down [time] of %livingentities%", 0, "time");
        safeReg("%livingentities%'[s] (duplicat(e|ing|ion)|clon(e|ing)) cool[ ]down [time]", 0, "time");
        safeReg("[the] (lunar|moon) phase[s] of %worlds%", 0, "moon phase");
        safeReg("%worlds%'[s] (lunar|moon) phase[s]", 0, "moon phase");
        safeReg("[the] (invulnerability|invincibility|no damage) time[[ ]span] of %livingentities%", 0, "no damage time", "damage", "time");
        safeReg("%livingentities%'[s] (invulnerability|invincibility|no damage) time[[ ]span]", 0, "no damage time", "damage", "time");
        safeReg("[the] (tablist[ed]|listed) players of %players%", 0, "listed players");
        safeReg("%players%'[s] (tablist[ed]|listed) players", 0, "listed players");
        safeReg("[the] [([currently] selected|current)] [game] (language|locale) [setting] of %players%", 0, "locale setting", "game language", "language", "locale");
        safeReg("%players%'[s] [([currently] selected|current)] [game] (language|locale) [setting]", 0, "locale setting", "game language", "language", "locale");
        safeReg("%worlds%'[s] difficult(y|ies)", 0, "y");
        safeReg("[the] item[[ ]stack] (amount|size|number) of %slots/itemtypes/itemstacks%", 0, "amount", "size");
        safeReg("%slots/itemtypes/itemstacks%'[s] item[[ ]stack] (amount|size|number)", 0, "amount", "size");
        safeReg("[the] (1¦horizontal|) facing of %livingentities/blocks%", 0, "horizontal facing", "facing");
        safeReg("%livingentities/blocks%'[s] (1¦horizontal|) facing", 0, "horizontal facing", "facing");
        safeReg("[the] [(-1:min|1:max)[imum]] [spawner] spawn delay of %blocks%", 0, "spawner spawn delay", "spawn delay");
        safeReg("%blocks%'[s] [(-1:min|1:max)[imum]] [spawner] spawn delay", 0, "spawner spawn delay", "spawn delay");
        safeReg("[the] [:relative] (player|client) time of %players%", 0, "time");
        safeReg("%players%'[s] [:relative] (player|client) time", 0, "time");
        safeReg("[the] (exact|true) location of %blocks%", 0, "true location", "location");
        safeReg("%blocks%'[s] (exact|true) location", 0, "true location", "location");
        safeReg("[the] (left|:right) shoulder entity of %players%", 0, "right", "left");
        safeReg("%players%'[s] (left|:right) shoulder entity", 0, "right", "left");
        safeReg("%players%'[s] idle (time|duration)", 0, "idle time", "time");
        safeReg("[the] [attribute] modifier (0:id|1:amount|2:slot|3:operation) of %attributemodifiers%", 0, "amount");
        safeReg("%attributemodifiers%'[s] [attribute] modifier (0:id|1:amount|2:slot|3:operation)", 0, "amount");
        safeReg("block[ ](data|state) of %blocks% without update[s]", 0, "block data");
        safeReg("[the] (min|:max) height of %worlds%", 0, "max height");
        safeReg("%worlds%'[s] (min|:max) height", 0, "max height");
        safeReg("[the] max entit(ies|y storage) of %blocks%", 0, "y");
        safeReg("%blocks%'[s] max entit(ies|y storage)", 0, "y");
        safeReg("[the] [armor ]trim (material|pat:pattern) of %armortrims%", 0, "armor trim material", "trim material", "armor trim");
        safeReg("%armortrims%'[s] [armor ]trim (material|pat:pattern)", 0, "armor trim material", "trim material", "armor trim");
        safeReg("[the] (environment|1:world type|2:world seed|3:gen[erator] settings|4:generator|5:should gen[erate] structures|6:[is] hardcore|7:load on start|8:fixed spawn location) [option] of %worldcreator%", 0, "environment", "location", "world", "type");
        safeReg("%worldcreator%'[s] (environment|1:world type|2:world seed|3:gen[erator] settings|4:generator|5:should gen[erate] structures|6:[is] hardcore|7:load on start|8:fixed spawn location) [option]", 0, "environment", "location", "world", "type");
        safeReg("[the] [virtual] (machine|furnace) inventory of %machines%", 0, "furnace inventory", "inventory", "furnace");
        safeReg("%machines%'[s] [virtual] (machine|furnace) inventory", 0, "furnace inventory", "inventory", "furnace");
        safeReg("[the] [virtual] (machine|furnace) (id|uuid) of %machines%", 0, "furnace id", "furnace", "uuid");
        safeReg("%machines%'[s] [virtual] (machine|furnace) (id|uuid)", 0, "furnace id", "furnace", "uuid");
        safeReg("[the] [virtual] (machine|furnace) name of %machines%", 0, "furnace name", "furnace", "name");
        safeReg("%machines%'[s] [virtual] (machine|furnace) name", 0, "furnace name", "furnace", "name");
        safeReg("%bounds%'[s] bound (0:center|(1:greater|2:lesser) corner)", 0, "center");
        safeReg("[the] component team (prefix|1:suffix) of %teams%", 0, "component team prefix", "team prefix");
        safeReg("%teams%'[s] component team (prefix|1:suffix)", 0, "component team prefix", "team prefix");
        safeReg("[the] component (player|tab)[ ]list name of %players%", 0, "tab list name", "name");
        safeReg("%players%'[s] component (player|tab)[ ]list name", 0, "tab list name", "name");
        safeReg("[the] component (player|tab)[ ]list (header|:header) of %players%", 0, "tab list header");
        safeReg("%players%'[s] component (player|tab)[ ]list (header|:header)", 0, "tab list header");
        safeReg("[the] component (player|tab)[ ]list (footer|:footer) of %players%", 0, "tab list footer");
        safeReg("%players%'[s] component (player|tab)[ ]list (footer|:footer)", 0, "tab list footer");
        safeReg("[the] component (:item|(custom|display)) name of %itemstacks/itemtypes/slots%", 0, "display name", "name");
        safeReg("%itemstacks/itemtypes/slots%'[s] component (:item|(custom|display)) name", 0, "display name", "name");
        safeReg("[the] component inventory (name|title) of %inventories%", 0, "inventory", "name");
        safeReg("%inventories%'[s] component inventory (name|title)", 0, "inventory", "name");
        safeReg("[the] component entity [:custom|:display] name of %entities%", 0, "component entity display name", "display name", "name");
        safeReg("%entities%'[s] component entity [:custom|:display] name", 0, "component entity display name", "display name", "name");
        safeReg("[the] (color|1:bold|2:italic|3:(obfuscate[d]|magic)|4:strikethrough|5:underline[d]|6:font|7:insert[ion]|8:fallback|9:shadow color) format of %textcomps%", 0, "strikethrough", "obfuscate", "underline", "italic", "color");
        safeReg("%textcomps%'[s] (color|1:bold|2:italic|3:(obfuscate[d]|magic)|4:strikethrough|5:underline[d]|6:font|7:insert[ion]|8:fallback|9:shadow color) format", 0, "strikethrough", "obfuscate", "underline", "italic", "color");
        safeReg("[the] (min|:max) wait time of %entities%", 0, "time");
        safeReg("%entities%'[s] (min|:max) wait time", 0, "time");
        safeReg("(awarded|1:remaining) criteria of %advancementpro%", 0, "remaining criteria", "remaining");
        safeReg("[the] (allow friendly fire|1:can see friendly invisibles) team state of %teams%", 0, "can see friendly invisibles team state", "friendly invisibles team state", "can see friendly invisibles", "allow friendly fire");
        safeReg("%teams%'[s] (allow friendly fire|1:can see friendly invisibles) team state", 0, "can see friendly invisibles team state", "friendly invisibles team state", "can see friendly invisibles", "allow friendly fire");
        safeReg("merchant recipe (0:demand|1:max uses|2:price multiplier|3:special price|4:uses|5:villager experience) of %merchantrecipe%", 0, "villager experience", "experience");
        safeReg("[boss[ ]]bar (color|colour) of %bossbar%", 0, "boss bar color", "bar color", "colour", "color");
        safeReg("[the] [creeper] max[imum] fuse tick[s] of %livingentities%", 0, "max fuse ticks");
        safeReg("%livingentities%'[s] [creeper] max[imum] fuse tick[s]", 0, "max fuse ticks");
        safeReg("[the] fall[en] (distance|height) of %entities%", 0, "fall distance", "fall height");
        safeReg("%entities%'[s] fall[en] (distance|height)", 0, "fall distance", "fall height");
        safeReg("[the] required (player|activation) range of %blocks%", 0, "required player range", "required activation range");
        safeReg("[the] max nearby [spawner] entities of %blocks%", 0, "max nearby spawner entities", "max nearby entities");
        safeReg("[the] [spawner] spawn count of %blocks%", 0, "spawner spawn count", "spawn count");
        safeReg("[the] [spawner] spawn range of %blocks%", 0, "spawner spawn range", "spawn range");
        safeReg("block[ ]state offset[s] of %blockstates%", 0, "block state offsets");
        safeReg("[the] stored enchant[ment]s of %itemstacks/itemtypes/slots%", 0, "stored enchantments", "stored enchants", "stored enchantment");
        safeReg("%itemstacks/itemtypes/slots%'[s] stored enchant[ment]s", 0, "stored enchantments", "stored enchants", "stored enchantment");
        safeReg("[the] (:alpha|:red|:green|:blue) (value|component) of %colors%", 0, "alpha value", "red value", "green value", "blue value", "alpha component", "red component", "green component", "blue component");
        safeReg("%colors%'[s] (:alpha|:red|:green|:blue) (value|component)", 0, "alpha value", "red value", "green value", "blue value", "alpha component", "red component", "green component", "blue component");

        // gap-fill exact wordings for handlers in SkriptGapFillSyntax
        safeReg("[the] [:max[imum]] (dust|brush)[ed|ing] (value|stage|progress[ion]) of %blocks/blockdatas%", 0,
                "dusted stage", "dusted value", "dusted progress", "dusted progression", "brushing stage", "brushing value", "brushing progress", "brushing progression", "dust stage", "dust value", "dust progress", "dust progression", "brush stage", "brush value", "brush progress", "brush progression",
                "maximum dusted stage", "max dusted stage", "maximum dusted value", "max dusted value", "maximum dusted progress", "max dusted progress", "maximum dusted progression", "max dusted progression", "maximum dust stage", "max dust stage", "maximum brush stage", "max brush stage");
        safeReg("%blocks/blockdatas%'[s] [:max[imum]] (dust|brush)[ed|ing] (value|stage|progress[ion])", 0,
                "dusted stage", "dusted value", "dusted progress", "dusted progression", "brushing stage", "brushing value", "brushing progress", "brushing progression", "dust stage", "dust value", "dust progress", "dust progression", "brush stage", "brush value", "brush progress", "brush progression",
                "maximum dusted stage", "max dusted stage", "maximum dusted value", "max dusted value", "maximum dusted progress", "max dusted progress", "maximum dusted progression", "max dusted progression", "maximum dust stage", "max dust stage", "maximum brush stage", "max brush stage");
        safeReg("[the] (attached|hit) block[multiple:s] of %projectiles%", 0, "attached block", "hit block", "attached blocks", "hit blocks");
        safeReg("%projectiles%'[s] (attached|hit) block[multiple:s]", 0, "attached block", "hit block", "attached blocks", "hit blocks");
        safeReg("[the] [:max[imum]] domestication level of %livingentities%", 0, "domestication level", "maximum domestication level", "max domestication level");
        safeReg("%livingentities%'[s] [:max[imum]] domestication level", 0, "domestication level", "maximum domestication level", "max domestication level");
        safeReg("[the] [:(min|max)[imum]] [sea] pickle(s| (count|amount)) of %blocks%", 0, "sea pickles", "sea pickle count", "sea pickle amount", "minimum sea pickles", "maximum sea pickles");
        safeReg("%blocks%'[s] [:(min|max)[imum]] [sea] pickle(s| (count|amount))", 0, "sea pickles", "sea pickle count", "sea pickle amount", "minimum sea pickles", "maximum sea pickles");
        safeReg("[the] [:max[imum]] age of %blocks/entities%", 0, "age");
        safeReg("%blocks/entities%'[s] [:max[imum]] age", 0, "age");
        safeReg("[the] [:max[imum]] (burn[ing]|fire) (time|duration) of %entities%", 0, "burning time", "fire time", "burning duration", "fire duration");
        safeReg("%entities%'[s] [:max[imum]] (burn[ing]|fire) (time|duration)", 0, "burning time", "fire time", "burning duration", "fire duration");
        safeReg("[the] [anvil] [item] [:max[imum]] repair cost of %inventories%", 0, "repair cost", "anvil repair cost", "anvil item repair cost", "maximum repair cost", "max repair cost");
        safeReg("%inventories%'[s] [anvil] [item] [:max[imum]] repair cost", 0, "repair cost", "anvil repair cost", "anvil item repair cost", "maximum repair cost", "max repair cost");
        safeReg("[the] target flower of %blocks%", 0, "target flower");
        safeReg("%blocks%'[s] target flower", 0, "target flower");
        safeReg("[the] target jukebox of %livingentities%", 0, "target jukebox");
        safeReg("%livingentities%'[s] target jukebox", 0, "target jukebox");
        safeReg("[the] [:max[imum]] charge[s] of %blocks%", 0, "charges", "charge", "maximum charges", "max charges");
        safeReg("%blocks%'[s] [:max[imum]] charge[s]", 0, "charges", "charge", "maximum charges", "max charges");
        safeReg("%blocks%'[s] required (player|activation) range", 0, "required player range", "required activation range");
        safeReg("%blocks%'[s] max nearby [spawner] entities", 0, "max nearby spawner entities", "max nearby entities");
        safeReg("%blocks%'[s] [spawner] spawn count", 0, "spawner spawn count", "spawn count");
        safeReg("%blocks%'[s] [spawner] spawn range", 0, "spawner spawn range", "spawn range");
    }
}
