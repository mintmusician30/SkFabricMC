package dev.skfabric.mc;

import dev.skfabric.engine.Bus;
import dev.skfabric.engine.Ctx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Generic bridge used by the table-generated `Gen*Mixin` classes: builds an event context from the hooked object
 * (entity, player, block entity) plus optional key/value pairs and fires the named script event.
 */
public final class McHooks {
    private McHooks() {}
    /** True while BaseSpawner.serverTick is running (set by GenSpawnerMixin). */
    public static volatile boolean inSpawner;

    private static void fill(Ctx c, Object self, Object[] kv) {
        if (self instanceof Entity e) {
            c.set("entity", e);
            if (e.level() instanceof ServerLevel lv) c.set("world", lv);
            if (e instanceof ServerPlayer p) c.set("player", p);
        } else if (self != null && Mc.tryInvoke(self, "getBlockPos") instanceof net.minecraft.core.BlockPos pos && Mc.tryInvoke(self, "getLevel") instanceof ServerLevel lv) {
            c.set("block", new Mc.Blk(lv, pos)).set("world", lv);
        }
        for (int i = 0; i + 1 < kv.length; i += 2) c.set(String.valueOf(kv[i]), kv[i + 1]);
    }
    public static void fire(String ev, Object self, Object... kv) {
        if (!Bus.has(ev)) return;
        try { Bus.fire(ev, c -> fill(c, self, kv)); } catch (RuntimeException e) { Bus.error("[hooks] " + ev + ": " + e, e); }
    }
    /** @return true if a script cancelled the event. */
    public static boolean cancelled(String ev, Object self, Object... kv) {
        if (!Bus.has(ev)) return false;
        try { return Bus.fire(ev, c -> fill(c, self, kv)).cancelled; } catch (RuntimeException e) { Bus.error("[hooks] " + ev + ": " + e, e); return false; }
    }

    /** Fires a block-centred event from a static or level-based hook (no entity/block-entity `this`). */
    public static void fireAt(String ev, net.minecraft.world.level.Level lv, net.minecraft.core.BlockPos pos, Object... kv) { fireAtResult(ev, lv, pos, kv); }
    /** Fires a block-position event and returns its context so hooks can honour cancel / event values. */
    public static Ctx fireAtResult(String ev, net.minecraft.world.level.Level lv, net.minecraft.core.BlockPos pos, Object... kv) {
        if (!Bus.has(ev) || !(lv instanceof ServerLevel sl)) return null;
        try {
            return Bus.fire(ev, c -> {
                c.set("block", new Mc.Blk(sl, pos)).set("world", sl);
                for (int i = 0; i + 1 < kv.length; i += 2) c.set(String.valueOf(kv[i]), kv[i + 1]);
            });
        } catch (RuntimeException e) { Bus.error("[hooks] " + ev + ": " + e, e); return null; }
    }
    /** Block snapshot taken at the head of ServerLevel#tickPrecipitation so the return hook can tell whether snow/ice formed. */
    public static final ThreadLocal<net.minecraft.world.level.block.state.BlockState[]> FORM_BEFORE = new ThreadLocal<>();
    /** Players whose death script asked to keep inventory / experience (consumed by restoreFrom). */
    public static final java.util.Set<java.util.UUID> KEEP_INVENTORY = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static final java.util.Set<java.util.UUID> KEEP_XP = java.util.concurrent.ConcurrentHashMap.newKeySet();
}
