package dev.skfabric.mc;

import dev.skfabric.engine.Bus;
import dev.skfabric.engine.Ctx;
import dev.skfabric.mc.Mc.Blk;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.*;

/**
 * Event-context producers added in build 10 for the dead context expressions (exploded/absorbed/moved blocks, affected entities,
 * projectile force, egg hatching, inventory close reason, server icon). Called from the mixins in dev.skfabric.mixin.
 * Everything here runs on the server thread; the thread-locals are per-operation scratch space that each hook clears itself.
 */
public final class McProducers {
    private McProducers() {}

    // ---------------------------------------------------------------- sponge
    private static final ThreadLocal<List<BlockPos>> SPONGE = new ThreadLocal<>();
    public static void spongeBegin() { SPONGE.set(Bus.has("sponge absorb") ? new ArrayList<>() : null); }
    public static void spongeAbsorbed(BlockPos pos) { List<BlockPos> l = SPONGE.get(); if (l != null) l.add(pos.immutable()); }
    /** Fired after the sponge has soaked up its water (vanilla offers no earlier point that knows the positions), so it cannot be cancelled. */
    public static void spongeEnd(Level level, BlockPos sponge) {
        List<BlockPos> l = SPONGE.get(); SPONGE.remove();
        if (l == null || l.isEmpty() || !(level instanceof ServerLevel w)) return;
        List<Object> blocks = new ArrayList<>(); for (BlockPos p : l) blocks.add(new Blk(w, p));
        McHooks.fireAt("sponge absorb", w, sponge, "absorbed-blocks", blocks);
    }

    // ---------------------------------------------------------------- area effect cloud
    private static final ThreadLocal<List<LivingEntity>> CLOUD = new ThreadLocal<>();
    public static void cloudBegin() { CLOUD.set(Bus.has("area effect cloud effect") ? new ArrayList<>() : null); }
    public static void cloudAffected(Object victim) { List<LivingEntity> l = CLOUD.get(); if (l != null && victim instanceof LivingEntity e) l.add(e); }
    /** Fired once per application round, only when at least one entity was actually affected (after the effects were applied). */
    public static void cloudEnd(Entity cloud) {
        List<LivingEntity> l = CLOUD.get(); CLOUD.remove();
        if (l == null || l.isEmpty()) return;
        McHooks.fire("area effect cloud effect", cloud, "affected-entities", new ArrayList<Object>(l));
    }

    // ---------------------------------------------------------------- piston
    /** Blocks the piston is about to push (vanilla's own structure resolver; it is side-effect free). Null when the move would fail or nobody listens. */
    public static List<Object> pistonMoved(Level lvl, BlockPos pos, net.minecraft.core.Direction dir, boolean extending, List<Object> destroyed) {
        if (!(lvl instanceof ServerLevel w)) return null;
        var resolver = new net.minecraft.world.level.block.piston.PistonStructureResolver(lvl, pos, dir, extending);
        if (!resolver.resolve()) return null;
        List<Object> moved = new ArrayList<>();
        for (BlockPos p : resolver.getToPush()) moved.add(new Blk(w, p));
        for (BlockPos p : resolver.getToDestroy()) destroyed.add(new Blk(w, p));
        return moved;
    }

    // ---------------------------------------------------------------- projectile force
    private static final ThreadLocal<Float> FORCE = new ThreadLocal<>();
    /** Fires `shoot` with the launch force (`projectile force`) of a bow/crossbow/other projectile weapon; a script may change it. */
    public static void shootBegin(LivingEntity shooter, net.minecraft.world.item.ItemStack weapon, float power) {
        FORCE.remove();
        if (!(shooter.level() instanceof ServerLevel w) || !Bus.has("shoot")) return;
        Ctx r;
        try {
            r = Bus.fire("shoot", c -> {
                c.set("shooter", shooter).set("entity", shooter).set("world", w).set("bow", weapon.copy()).set("item", weapon.copy());
                if (shooter instanceof net.minecraft.server.level.ServerPlayer p) c.set("player", p);
                c.set("projectile-force", (double) power).set("force", (double) power);
            });
        } catch (RuntimeException e) { Bus.error("[hooks] shoot force: " + e, e); return; }
        if (r.get("projectile-force") instanceof Number n && n.floatValue() != power) FORCE.set(Math.max(0f, n.floatValue()));
    }
    public static float shootForce(float power) { Float f = FORCE.get(); FORCE.remove(); return f == null ? power : f; }

    // ---------------------------------------------------------------- egg hatching
    /** The hatch decision made before vanilla's own rolls: -1 means "no pre-roll, let vanilla roll". */
    public record Hatch(int count) {}
    private static final ThreadLocal<Hatch> HATCH = new ThreadLocal<>();
    /**
     * Rolls the egg exactly as ThrownEgg#onHit does (1/8 to hatch, then 1/32 for four instead of one; the same RandomSource calls in the
     * same order), publishes `hatching number` / `hatching entity type`, and stores the result so the redirected rolls replay it.
     * @return true if a script cancelled the event
     */
    public static boolean eggBegin(Entity egg, Object owner) {
        HATCH.remove();
        if (!(egg.level() instanceof ServerLevel w) || !Bus.has("egg throw")) return false;
        var random = w.getRandom();
        int count = random.nextInt(8) == 0 ? (random.nextInt(32) == 0 ? 4 : 1) : 0;
        Ctx r;
        try {
            r = Bus.fire("egg throw", c -> c.set("entity", egg).set("projectile", egg).set("world", w)
                    .set("player", owner instanceof net.minecraft.server.level.ServerPlayer p ? p : null).set("shooter", owner)
                    .set("hatching", count > 0).set("hatching-number", (double) count).set("hatching-entity-type", net.minecraft.world.entity.EntityTypes.CHICKEN));
        } catch (RuntimeException e) { Bus.error("[hooks] egg throw: " + e, e); HATCH.set(new Hatch(count)); return false; }
        if (r.cancelled) { HATCH.remove(); return true; }
        int n = count;
        if (r.get("hatching") instanceof Boolean b && !b) n = 0;
        if (r.get("hatching-number") instanceof Number num) n = num.intValue() <= 0 ? 0 : (num.intValue() >= 4 ? 4 : 1);   // vanilla only has 1 or 4
        HATCH.set(new Hatch(n));
        return false;
    }
    /** Replays the pre-rolled value for one of ThrownEgg#onHit's two RandomSource#nextInt calls (bound 8 = hatch check, 32 = quadruple check). */
    public static int eggRoll(net.minecraft.util.RandomSource random, int bound) {
        Hatch h = HATCH.get();
        if (h == null || (bound != 8 && bound != 32)) return random.nextInt(bound);
        return bound == 8 ? (h.count() > 0 ? 0 : 1) : (h.count() == 4 ? 0 : 1);
    }
    public static void eggEnd() { HATCH.remove(); }

    // ---------------------------------------------------------------- inventory close reason
    private static final ThreadLocal<String> CLOSE = new ThreadLocal<>();
    /** Marks the code path that is about to close a container; the innermost caller that already set a reason wins. */
    public static void closeBegin(String reason) { if (CLOSE.get() == null) CLOSE.set(reason); }
    public static void closeEnd(String reason) { if (reason.equals(CLOSE.get())) CLOSE.remove(); }
    /** Reason for the close being reported now. Vanilla has no reason parameter, so anything not made by a known path is `unknown` (scripts, commands, other mods). */
    public static String takeCloseReason() { String r = CLOSE.get(); return r == null ? "unknown" : r; }

    // ---------------------------------------------------------------- server icon
    /** The server's current status icon (server-icon.png as the status ping sends it). */
    public record ServerIcon(byte[] bytes) {
        @Override public String toString() { return "server icon (" + bytes.length + " bytes)"; }
        @Override public boolean equals(Object o) { return o instanceof ServerIcon i && Arrays.equals(bytes, i.bytes); }
        @Override public int hashCode() { return Arrays.hashCode(bytes); }
    }
    public static ServerIcon serverIcon() {
        if (Mc.server == null) return null;
        var status = Mc.server.getStatus();
        if (status == null) return null;
        return status.favicon().map(f -> new ServerIcon(f.iconBytes())).orElse(null);
    }
}
