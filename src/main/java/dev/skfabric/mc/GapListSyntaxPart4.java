package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.*;
import java.util.function.Function;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Gap-list syntax, part 4: the server tick rate manager (freeze, sprint, step, tick rate) and ray tracing. */
public final class GapListSyntaxPart4 {
    private GapListSyntaxPart4() {}

    /** Result of a ray trace; any of block, face and entity may be null when nothing of that kind was hit. */
    public record RayHit(ServerLevel level, Vec3 pos, Blk block, String face, Entity entity) {
        @Override public String toString() { return "ray trace result at " + String.format("%.1f, %.1f, %.1f", pos.x, pos.y, pos.z); }
    }

    private static ServerTickRateManager ticks() { return Mc.server.tickRateManager(); }
    private static int ticksOf(Object o) { return Math.max(0, (int) Types.toNum(o)); }

    private static RayHit trace(ServerLevel level, Vec3 start, Vec3 dir, double max, double size, Entity self) {
        if (dir.lengthSqr() == 0) return null;
        Vec3 end = start.add(dir.normalize().scale(max));
        BlockHitResult bh = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self == null ? CollisionContext.empty() : CollisionContext.of(self)));
        double best = bh.getType() == HitResult.Type.BLOCK ? bh.getLocation().distanceToSqr(start) : Double.MAX_VALUE;
        Entity hit = null; Vec3 hitPos = null;
        AABB box = new AABB(start, end).inflate(Math.max(size, 0) + 1);
        for (Entity e : level.getEntities((Entity) null, box, x -> x != self && !x.isSpectator() && x.isPickable())) {
            AABB bb = e.getBoundingBox().inflate(Math.max(size, 0));
            Optional<Vec3> p = bb.contains(start) ? Optional.of(start) : bb.clip(start, end);
            if (p.isPresent()) { double d = p.get().distanceToSqr(start); if (d < best) { best = d; hit = e; hitPos = p.get(); } }
        }
        if (hit != null) return new RayHit(level, hitPos, null, null, hit);
        if (bh.getType() == HitResult.Type.BLOCK) return new RayHit(level, bh.getLocation(), new Blk(level, bh.getBlockPos()), bh.getDirection().getName(), null);
        return null;
    }

    private static void hitExpr(String name, Function<RayHit, Object> f) {
        for (String p : new String[]{"[the] [ray[ ]trace] hit " + name + " of %raytraceresults%", "%raytraceresults%'[s] [ray[ ]trace] hit " + name})
            expr(p, a -> c -> { List<Object> o = new ArrayList<>(); for (Object r : a[0].all(c)) if (r instanceof RayHit h) { Object v = f.apply(h); if (v != null) o.add(v); } return o; });
    }

    public static void register() {
        // ---- tick rate manager
        expr("server tick rate", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { return List.of((double) ticks().tickrate()); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                float cur = ticks().tickrate(), n = v.isEmpty() ? 20f : (float) Types.toNum(v.get(0));
                ticks().setTickRate(Math.max(1f, Math.min(10000f, switch (m) { case SET -> n; case ADD -> cur + n; case REMOVE -> cur - n; case DELETE -> 20f; })));
            }
        });
        expr("server (frozen|freeze) state", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { return List.of(ticks().isFrozen()); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) { ticks().setFrozen(m != Mode.DELETE && !v.isEmpty() && Types.truthy(v.get(0))); }
        });
        effect("request [the] (game|server) to sprint %timespan%", (c, a) -> ticks().requestGameToSprint(ticksOf(a[0].one(c))));
        effect("step [the] (game|server) [if frozen] [by] %timespan%", (c, a) -> ticks().stepGameIfPaused(ticksOf(a[0].one(c))));
        effect("stop sprinting [the] (game|server)", (c, a) -> ticks().stopSprinting());
        effect("stop stepping [the] (game|server)", (c, a) -> ticks().stopStepping());
        cond("[the] (server|game) is [currently] sprinting", (c, a) -> ticks().isSprinting());
        cond("[the] (server|game) (isn't|is not) [currently] sprinting", (c, a) -> !ticks().isSprinting());
        cond("[the] (server|game) is [currently] stepping", (c, a) -> ticks().isSteppingForward());
        cond("[the] (server|game) (isn't|is not) [currently] stepping", (c, a) -> !ticks().isSteppingForward());
        cond("[the] (server|game) is [currently] frozen", (c, a) -> ticks().isFrozen());
        cond("[the] (server|game) (isn't|is not) [currently] frozen", (c, a) -> !ticks().isFrozen());
        cond("[the] (server|game) is [currently] running normally", (c, a) -> !ticks().isFrozen());
        cond("[the] (server|game) (isn't|is not) [currently] running normally", (c, a) -> ticks().isFrozen());

        // ---- ray tracing (default reach 100 blocks, ray size 0)
        expr("ray[ ]trace from %livingentities% [with max distance %-number%] [with ray size %-number%]", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (LivingEntity e : Mc.of(a[0], c, LivingEntity.class)) {
                if (!(e.level() instanceof ServerLevel l)) continue;
                RayHit h = trace(l, e.getEyePosition(), e.getViewVector(1f), a[1] == null ? 100 : Types.toNum(a[1].one(c)), a[2] == null ? 0 : Types.toNum(a[2].one(c)), e);
                if (h != null) out.add(h);
            }
            return out;
        });
        expr("ray[ ]trace from %location% along %vectors% [with max distance %-number%] [with ray size %-number%]", a -> c -> {
            List<Object> out = new ArrayList<>(); Loc l = Mc.needLoc(a[0], c);
            for (Object v : a[1].all(c)) {
                if (!(v instanceof Types.Vector d)) continue;
                RayHit h = trace(l.level(), new Vec3(l.x(), l.y(), l.z()), new Vec3(d.x(), d.y(), d.z()), a[2] == null ? 100 : Types.toNum(a[2].one(c)), a[3] == null ? 0 : Types.toNum(a[3].one(c)), null);
                if (h != null) out.add(h);
            }
            return out;
        });
        hitExpr("(position|vector)", h -> new Types.Vector(h.pos().x, h.pos().y, h.pos().z));
        hitExpr("location", h -> new Loc(h.level(), h.pos().x, h.pos().y, h.pos().z, 0f, 0f));
        hitExpr("block", RayHit::block);
        hitExpr("blockface", RayHit::face);
        hitExpr("entity", RayHit::entity);
    }
}
