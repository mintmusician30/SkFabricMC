package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.List;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.event;

/** Chunk loading, hurt/container animations, block breaking with effects, sign GUIs, tick/entity-lifecycle events, poses and world heights. */
public final class SkriptEffectsEventsParity {
    private SkriptEffectsEventsParity() {}

    private static void loadChunk(ServerLevel w, int cx, int cz) { if (w != null) w.getChunk(cx, cz, ChunkStatus.FULL, true); }
    private static ServerLevel levelOf(Object o) { Loc l = Mc.locOf(o); return l == null ? null : l.level(); }

    public static void register() {
        // ---- chunks
        effect("[:async] load [all] chunks within %location% and %location% [ticket:with ticket[s]]", (c, a) -> {
            Loc p = Mc.locOf(a[0].one(c)), q = Mc.locOf(a[1].one(c)); if (p == null || q == null || p.level() == null) return;
            int x1 = (int) Math.floor(Math.min(p.x(), q.x())) >> 4, x2 = (int) Math.floor(Math.max(p.x(), q.x())) >> 4;
            int z1 = (int) Math.floor(Math.min(p.z(), q.z())) >> 4, z2 = (int) Math.floor(Math.max(p.z(), q.z())) >> 4;
            if ((long) (x2 - x1 + 1) * (z2 - z1 + 1) > 4096) return; // guard against accidentally loading a huge area
            for (int x = x1; x <= x2; x++) for (int z = z1; z <= z2; z++) loadChunk(p.level(), x, z);
        });
        effect("[:async] load chunk at %location% [ticket:with ticket]", (c, a) -> { Loc l = Mc.locOf(a[0].one(c)); if (l != null) loadChunk(l.level(), (int) Math.floor(l.x()) >> 4, (int) Math.floor(l.z()) >> 4); });
        effect("[:async] load chunk at %number%,[ ]%number% (in|of) [world] %world% [ticket:with ticket]", (c, a) -> loadChunk(McEffects.world(a[2], c), (int) Types.toNum(a[0].one(c)), (int) Types.toNum(a[1].one(c))));
        effect("[:async] load chunk with [chunk ]key %number% (in|of) [world] %world% [ticket:with ticket]", (c, a) -> {
            long k = (long) Types.toNum(a[0].one(c)); loadChunk(McEffects.world(a[1], c), (int) (k & 0xFFFFFFFFL), (int) (k >>> 32));
        });

        // ---- animations
        effect("play hurt animation on %entities%[ with yaw %-number%]", (c, a) -> {
            float yaw = a[1] == null ? 0f : (float) Types.toNum(a[1].one(c));
            for (Entity e : Mc.entities(a[0], c)) {
                if (!(e instanceof LivingEntity) || !(e.level() instanceof ServerLevel w)) continue;
                ClientboundHurtAnimationPacket pk = new ClientboundHurtAnimationPacket(e.getId(), yaw);
                for (ServerPlayer p : w.players()) if (p.distanceToSqr(e) < 64 * 64 || p == e) p.connection.send(pk);
            }
        });
        effect("play open animation on %blocks%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof Blk b) b.level().blockEvent(b.pos(), b.level().getBlockState(b.pos()).getBlock(), 1, 1); });
        effect("play close animation on %blocks%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof Blk b) b.level().blockEvent(b.pos(), b.level().getBlockState(b.pos()).getBlock(), 1, 0); });

        // ---- breaking with effects (particles + sound + drops)
        effect("break %blocks% [naturally] with effects[ and with (experience|exp|xp)][ using %-itemtype%]", (c, a) -> {
            for (Object o : a[0].all(c)) if (o instanceof Blk b) b.level().destroyBlock(b.pos(), true);
        });

        // ---- sign GUI
        for (String side : new String[]{"", " back"}) {
            boolean front = side.isEmpty();
            effect("open %location%'[s] sign [gui]" + side + " to %players%", (c, a) -> openSign(a[0].one(c), a[1], c, front));
            effect("open sign [gui]" + side + " [(for|of)] %location% to %players%", (c, a) -> openSign(a[0].one(c), a[1], c, front));
        }

        // ---- conditions
        cond("%objects% can random[ly] tick", (c, a) -> randomTicks(a[0].all(c), true));
        cond("%objects% (can't|cannot) random[ly] tick", (c, a) -> randomTicks(a[0].all(c), false));

        // ---- events
        event("server tick start", "server tick start", null);
        event("server tick end", "server tick end", null);
        event("entity added to world", "entity add[ed] to world", null);
        event("entity removed from world", "entity remove[d] [from world]", null);

        // ---- properties
        SkriptPropertyParity.add("min height|minimum height|minimum build height", o -> o instanceof ServerLevel w ? (Object) (double) w.getMinY() : null, null);
        SkriptPropertyParity.add("max height|maximum height|maximum build height", o -> o instanceof ServerLevel w ? (Object) (double) w.getMaxY() : null, null);
        SkriptPropertyParity.add("full world time|full time", o -> o instanceof ServerLevel w && Mc.tryInvoke(w, "getDayTime") instanceof Long t ? new Types.Timespan(t) : null,
                (o, v) -> { if (o instanceof ServerLevel w && v instanceof Types.Timespan t) Mc.invoke(w, "setDayTime", t.ticks()); });
        SkriptPropertyParity.add("pose|fixed pose", o -> o instanceof Entity e ? e.getPose().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ') : null,
                (o, v) -> { if (o instanceof Entity e && v != null) { try { e.setPose(Pose.valueOf(Types.str(v).trim().toUpperCase(java.util.Locale.ROOT).replace(' ', '_'))); } catch (IllegalArgumentException ex) { /* unknown pose */ } } });
    }

    /** Fabric hooks for the lifecycle events above. */
    public static void registerHooks() {
        ServerTickEvents.START_SERVER_TICK.register(s -> { if (Bus.has("server tick start")) Bus.fire("server tick start", c -> {}); });
        ServerTickEvents.END_SERVER_TICK.register(s -> { if (Bus.has("server tick end")) Bus.fire("server tick end", c -> {}); });
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (Bus.has("entity added to world")) Bus.fire("entity added to world", c -> c.set("entity", entity).set("world", world).set("location", Mc.loc(entity)));
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (Bus.has("entity removed from world")) Bus.fire("entity removed from world", c -> c.set("entity", entity).set("world", world).set("location", Mc.loc(entity)));
        });
    }

    private static void openSign(Object where, Expr players, Ctx c, boolean front) {
        Loc l = Mc.locOf(where); if (l == null || l.level() == null) return;
        if (!(l.level().getBlockEntity(BlockPos.containing(l.x(), l.y(), l.z())) instanceof SignBlockEntity sign)) return;
        for (ServerPlayer p : Mc.players(players, c)) sign.setAllowedPlayerEditor(p.getUUID());
        for (ServerPlayer p : Mc.players(players, c)) p.openTextEdit(sign, front ? net.minecraft.world.level.block.entity.SignTextSlot.FRONT : net.minecraft.world.level.block.entity.SignTextSlot.BACK);
    }

    private static boolean randomTicks(List<Object> l, boolean want) {
        if (l.isEmpty()) return false;
        for (Object o : l) {
            boolean r;
            if (o instanceof Blk b) r = b.level().getBlockState(b.pos()).isRandomlyTicking();
            else if (o instanceof BlockState s) r = s.isRandomlyTicking();
            else { ItemStack s = Mc.stackOf(o); r = s != null && s.getItem() instanceof BlockItem bi && bi.getBlock().defaultBlockState().isRandomlyTicking(); }
            if (r != want) return false;
        }
        return true;
    }
}
