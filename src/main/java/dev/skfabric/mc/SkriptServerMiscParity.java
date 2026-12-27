package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.event;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Resource pack sending, using items, chunk keys, spawner delays, collision checks, server pause state and polled pose/air events. */
public final class SkriptServerMiscParity {
    private SkriptServerMiscParity() {}

    private static final Map<UUID, Pose> POSES = new HashMap<>();
    private static final Map<UUID, Integer> AIR = new HashMap<>();

    private static Object field(Object o, String n) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
        return null;
    }
    private static void setField(Object o, String n, Object v) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); f.set(o, v); return; } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
    }
    private static Object spawner(Object o) { return o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof SpawnerBlockEntity be ? be.getSpawner() : null; }
    private static Object delay(String n, Object o) { Object sp = spawner(o); return sp != null && field(sp, n) instanceof Number x ? (Object) x.doubleValue() : null; }
    private static void setDelay(String n, Object o, Object v) { Object sp = spawner(o); if (sp != null && v != null) { setField(sp, n, (int) Math.max(0, Types.toNum(v))); ((Blk) o).level().getBlockEntity(((Blk) o).pos()).setChanged(); } }

    public static void register() {
        cond("server is paused", (c, a) -> Mc.server != null && (Mc.tryInvoke(Mc.server, "isPaused") instanceof Boolean b ? b : Mc.server.tickRateManager().isFrozen()));
        cond("%entities% (would|will) collide (with|at) %objects%", (c, a) -> {
            List<Entity> es = Mc.entities(a[0], c); Object t = a[1].one(c); if (es.isEmpty()) return false;
            for (Entity e : es) {
                if (t instanceof Entity o) { if (!e.getBoundingBox().intersects(o.getBoundingBox())) return false; continue; }
                Loc l = t instanceof Blk b ? new Loc(b.level(), b.pos().getX() + 0.5, b.pos().getY(), b.pos().getZ() + 0.5, 0, 0) : Mc.locOf(t);
                if (l == null || !(e.level() instanceof ServerLevel w)) return false;
                AABB moved = e.getBoundingBox().move(l.x() - e.getX(), l.y() - e.getY(), l.z() - e.getZ());
                if (w.noCollision(e, moved)) return false;
            }
            return true; });

        effect("send [the] resource pack [from [[the] URL]] %string% with (uuid|id) %string%[ with hash %-string%][ with prompt %-string%] to %players%[ with force]", (c, a) -> {
            UUID id; try { id = UUID.fromString(Types.str(a[1].one(c)).trim()); } catch (IllegalArgumentException e) { id = UUID.nameUUIDFromBytes(Types.str(a[1].one(c)).getBytes()); }
            String hash = a[2] == null ? "" : Types.str(a[2].one(c)); Optional<Component> prompt = a[3] == null ? Optional.empty() : Optional.of(Mc.text(Types.str(a[3].one(c))));
            for (ServerPlayer p : Mc.players(a[4], c)) p.connection.send(new ClientboundResourcePackPushPacket(id, Types.str(a[0].one(c)), hash, false, prompt));
        });
        effect("make %livingentities% start using item[ in %-objects%]", (c, a) -> {
            InteractionHand h = a[1] != null && Types.str(a[1].one(c)).toLowerCase().contains("off") ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l) l.startUsingItem(h); });
        effect("make %livingentities% complete using active item", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l && l.isUsingItem()) Mc.tryInvoke(l, "completeUsingItem"); });

        expr("chunk key at %location%", a -> Expr.fn(c -> { Loc l = Mc.locOf(a[0].one(c)); return l == null ? null : (Object) (double) ChunkPos.pack((int) Math.floor(l.x()) >> 4, (int) Math.floor(l.z()) >> 4); }));
        expr("chunk key at %number%,[ ]%number%", a -> Expr.fn(c -> (Object) (double) ChunkPos.pack((int) Types.toNum(a[0].one(c)), (int) Types.toNum(a[1].one(c)))));

        add("exact location|true location", o -> {
            if (!(o instanceof Blk b)) return null; var shape = b.level().getBlockState(b.pos()).getCollisionShape(b.level(), b.pos());
            if (shape.isEmpty()) return new Loc(b.level(), b.pos().getX(), b.pos().getY(), b.pos().getZ(), 0, 0);
            AABB box = shape.bounds(); return new Loc(b.level(), b.pos().getX() + box.minX, b.pos().getY() + box.minY, b.pos().getZ() + box.minZ, 0, 0); }, null);
        add("spawn delay|spawner spawn delay", o -> delay("spawnDelay", o), (o, v) -> setDelay("spawnDelay", o, v));
        add("min spawn delay|minimum spawn delay|min spawner spawn delay|minimum spawner spawn delay", o -> delay("minSpawnDelay", o), (o, v) -> setDelay("minSpawnDelay", o, v));
        add("max spawn delay|maximum spawn delay|max spawner spawn delay|maximum spawner spawn delay", o -> delay("maxSpawnDelay", o), (o, v) -> setDelay("maxSpawnDelay", o, v));

        event("entity pose change", "entity (changed pose|pose change)", null);
        event("entity air change", "[entity] air change", null);
    }

    public static void registerHooks() {
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            boolean pose = Bus.has("entity pose change"), air = Bus.has("entity air change");
            if (!pose && !air) { if (!POSES.isEmpty()) POSES.clear(); if (!AIR.isEmpty()) AIR.clear(); return; }
            for (ServerLevel w : s.getAllLevels()) for (Entity e : w.getAllEntities()) {
                if (pose) { Pose old = POSES.put(e.getUUID(), e.getPose()); if (old != null && old != e.getPose()) { Pose from = old; Bus.fire("entity pose change", c -> c.set("entity", e).set("old pose", from.name().toLowerCase().replace('_', ' ')).set("new pose", e.getPose().name().toLowerCase().replace('_', ' ')).set("world", w)); } }
                if (air && e instanceof LivingEntity l) { Integer old = AIR.put(l.getUUID(), l.getAirSupply()); if (old != null && old != l.getAirSupply()) { int from = old; Bus.fire("entity air change", c -> c.set("entity", l).set("old air", (double) from).set("new air", (double) l.getAirSupply()).set("world", w)); } }
            }
        });
    }
}
