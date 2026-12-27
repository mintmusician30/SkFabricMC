package dev.skfabric.mc;

import dev.skfabric.engine.Bus;
import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.PumpkinBatch14;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.Syntax.event;

/**
 * Pumpkin catalog batch 14, Minecraft-facing: events synthesized by tick-polling player state (chunk entry, gliding,
 * swimming, armour, deep sleep, language, inventory slots), entity-spawn events, and the in-game clock driver for
 * `at <time>`. NOT compiled against 26.3 jars and NOT run on a live server; polling only runs while a script listens.
 */
public final class PumpkinBatch14Minecraft {
    private PumpkinBatch14Minecraft() {}

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final String[] ARMOR_NAMES = {"helmet", "chestplate", "leggings", "boots"};

    private static final class St {
        int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE, sleep; boolean glide, swim; String lang; ItemStack[] armor = new ItemStack[4]; ItemStack[] inv;
    }
    private static final Map<UUID, St> STATE = new HashMap<>();

    private static Predicate<Ctx> itemFilter(dev.skfabric.engine.Expr spec) { return spec == null ? null : c -> Mc.itemMatches(c.get("item"), spec.all(c)); }
    private static void fire(String ev, Consumer<Ctx> fill) { if (Bus.has(ev)) Bus.fire(ev, fill); }
    private static boolean differs(ItemStack a, ItemStack b) {
        if (a == null || b == null) return a != b;
        return !(ItemStack.isSameItemSameComponents(a, b) && a.getCount() == b.getCount());
    }

    public static void register() {
        event("chunk enter", "[player] (enter[s] [a] chunk|chunk enter[ing])", a -> null);                                  // 386-01
        event("glide toggle", "(gliding state change|toggl(e|ing) gliding)", a -> null);                                   // 459-01
        event("swim toggle", "[entity] toggl(e|ing) swim", a -> null);                                                     // 472-01
        event("swim toggle", "[entity] swim toggl(e|ing)", a -> null);                                                     // 472-02
        event("armor change", "[player] armo[u]r change[d]", a -> null);                                                   // 504-01
        event("deep sleep", "[player] deep sleep[ing]", a -> null);                                                        // 489-01
        event("language change", "[player] (language|locale) chang(e|ing)", a -> null);                                    // 468-01
        event("language change", "[player] chang(e|ing) (language|locale)", a -> null);                                    // 468-02
        event("inventory slot change", "[player] inventory slot chang(e|ing)", a -> null);                                 // 488-01
        event("xp orb spawn", "[e]xp[erience] [orb] spawn", a -> null);                                                    // 506-01
        event("xp orb spawn", "spawn of [a[n]] [e]xp[erience] [orb]", a -> null);                                          // 506-02
        event("item spawn", "item spawn[ing] [[of] %-itemtypes%]", a -> itemFilter(a[0]));                                 // 508-01
        event("lightning", "lightning [strike]", a -> null);                                                               // 430-01

        // ---- 084: script management effects (same file operations as /skript enable|disable|reload) ----
        effectDetailed("(1:(enable|load)|2:reload|3:disable|4:unload) script [file|named] %string% [print:with errors]", (c, a, s) -> scriptOp(Mc.str(a[0], c), s));
        effectDetailed("(1:(enable|load)|2:reload|3:disable|4:unload) skript file %string% [print:with errors]", (c, a, s) -> scriptOp(Mc.str(a[0], c), s));
        effectDetailed("(1:(enable|load)|2:reload|3:disable|4:unload) %scripts% [print:with errors]", (c, a, s) -> scriptOp(Mc.str(a[0], c), s));

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity.tickCount > 0) return;
            if (entity instanceof ItemEntity ie) fire("item spawn", c -> c.set("item", ie.getItem().copy()).set("entity", ie).set("world", world));
            else if (entity instanceof net.minecraft.world.entity.ExperienceOrb orb) fire("xp orb spawn", c -> c.set("entity", orb).set("world", world).set("experience", (double) orb.getValue()));
            else if (entity instanceof net.minecraft.world.entity.LightningBolt) fire("lightning", c -> c.set("entity", entity).set("world", world));
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerLevel lv : server.getAllLevels()) {                                 // `at <time>` driver
                if (Mc.tryInvoke(lv, "getDayTime") instanceof Long t) PumpkinBatch14.gameClock(lv, String.valueOf(lv.dimension().identifier()), t);
            }
            boolean any = Bus.has("chunk enter") || Bus.has("glide toggle") || Bus.has("swim toggle") || Bus.has("armor change")
                    || Bus.has("deep sleep") || Bus.has("language change") || Bus.has("inventory slot change");
            if (!any) { if (!STATE.isEmpty()) STATE.clear(); return; }
            Set<UUID> online = new HashSet<>();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                online.add(p.getUUID());
                try { poll(p, STATE.computeIfAbsent(p.getUUID(), k -> new St()), STATE.containsKey(p.getUUID())); }
                catch (RuntimeException e) { Bus.error("[events] " + e, e); }
            }
            STATE.keySet().retainAll(online);
        });
    }

    private static void poll(ServerPlayer p, St s, boolean seen) {
        ServerLevel lv = Mc.lvl(p);
        int cx = p.getBlockX() >> 4, cz = p.getBlockZ() >> 4;
        if (seen && (cx != s.cx || cz != s.cz)) { int ox = s.cx, oz = s.cz; fire("chunk enter", c -> c.set("player", p).set("world", lv).set("old-chunk-x", (double) ox).set("old-chunk-z", (double) oz).set("chunk-x", (double) cx).set("chunk-z", (double) cz)); }
        s.cx = cx; s.cz = cz;

        boolean gl = p.isFallFlying(), sw = p.isSwimming();
        if (seen && gl != s.glide) fire("glide toggle", c -> c.set("player", p).set("entity", p).set("state", gl).set("world", lv));
        if (seen && sw != s.swim) fire("swim toggle", c -> c.set("player", p).set("entity", p).set("state", sw).set("world", lv));
        s.glide = gl; s.swim = sw;

        int sl = p.getSleepTimer();
        if (seen && sl >= 100 && s.sleep < 100) fire("deep sleep", c -> c.set("player", p).set("world", lv));
        s.sleep = sl;

        if (Bus.has("language change")) {
            Object info = Mc.tryInvoke(p, "clientInformation"), lang = info == null ? null : Mc.tryInvoke(info, "language");
            String l = lang == null ? null : lang.toString();
            if (seen && l != null && s.lang != null && !l.equals(s.lang)) { String old = s.lang; fire("language change", c -> c.set("player", p).set("language", l).set("old-language", old).set("world", lv)); }
            if (l != null) s.lang = l;
        }
        if (Bus.has("armor change")) for (int i = 0; i < 4; i++) {
            ItemStack now = p.getItemBySlot(ARMOR[i]);
            if (seen && differs(s.armor[i], now)) { ItemStack old = s.armor[i] == null ? ItemStack.EMPTY : s.armor[i]; String slot = ARMOR_NAMES[i];
                fire("armor change", c -> c.set("player", p).set("old-item", old.copy()).set("item", now.copy()).set("slot", slot).set("world", lv)); }
            s.armor[i] = now.copy();
        }
        if (Bus.has("inventory slot change")) {
            net.minecraft.world.Container inv = p.getInventory(); int n = inv.getContainerSize();
            if (s.inv == null || s.inv.length != n) s.inv = new ItemStack[n]; 
            for (int i = 0; i < n; i++) {
                ItemStack now = inv.getItem(i);
                if (seen && s.inv[i] != null && differs(s.inv[i], now)) { ItemStack old = s.inv[i]; final int slot = i;
                    fire("inventory slot change", c -> c.set("player", p).set("slot", (double) slot).set("old-item", old.copy()).set("item", now.copy()).set("world", lv)); }
                s.inv[i] = now.copy();
            }
        } else s.inv = null;
    }

    /** Enable/load, reload, disable or unload one script; reload re-parses just that file. */
    private static void scriptOp(String name, String src) {
        String verb = src.trim().toLowerCase(Locale.ROOT).split("\\s+")[0];
        if (SkMod.scriptsDir == null) throw new dev.skfabric.engine.SkriptException("Scripts folder isn't ready yet");
        String f = name.endsWith(".sk") ? name : name + ".sk";
        boolean errors = src.toLowerCase(Locale.ROOT).contains("with errors");
        try {
            switch (verb) {
                case "unload" -> Bus.removeScript(f);
                case "disable" -> {
                    java.nio.file.Path from = SkMod.scriptsDir.resolve(f);
                    if (java.nio.file.Files.isRegularFile(from)) { Bus.removeScript(f); java.nio.file.Files.move(from, SkMod.scriptsDir.resolve(SkMod.disabledName(f))); }
                }
                case "enable", "load" -> {
                    java.nio.file.Path off = SkMod.scriptsDir.resolve(SkMod.disabledName(f));
                    if (java.nio.file.Files.isRegularFile(off)) java.nio.file.Files.move(off, SkMod.scriptsDir.resolve(SkMod.enabledName(f)));
                    reportErrors(SkMod.loadOne(SkMod.enabledName(f)), errors);
                }
                default -> reportErrors(SkMod.loadOne(f), errors);
            }
        } catch (java.io.IOException e) { throw new dev.skfabric.engine.SkriptException("Couldn't " + verb + " " + f + ": " + e.getMessage()); }
    }
    private static void reportErrors(List<String> errs, boolean print) { if (print) for (String e : errs) Bus.error("[script] " + e, null); }
}
