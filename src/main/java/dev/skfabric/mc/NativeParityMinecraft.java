package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;

import java.util.List;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import static dev.skfabric.engine.Syntax.*;

/** Minecraft-facing syntax added for native-parity: server list privacy and item despawn. Compiled against the 26.3 jars. */
public final class NativeParityMinecraft {
    private NativeParityMinecraft() {}

    /** Vanilla despawns dropped items after 6000 ticks (5 minutes). */
    private static final int ITEM_LIFESPAN = 6000;

    public static void register() {
        // 031: hide specific players from the server list
        effect("hide %players% (in|on|from) [the] server list", (c, a) -> { for (ServerPlayer p : Mc.of(a[0], c, ServerPlayer.class)) ServerListState.hide(p.getUUID()); });
        effect("hide %players%'[s] info[rmation] (in|on|from) [the] server list", (c, a) -> { for (ServerPlayer p : Mc.of(a[0], c, ServerPlayer.class)) ServerListState.hide(p.getUUID()); });
        effect("(show|reveal) %players% (in|on|to|from) [the] server list", (c, a) -> { for (ServerPlayer p : Mc.of(a[0], c, ServerPlayer.class)) ServerListState.show(p.getUUID()); });
        // 064: hide / show every player
        effect("hide [all] player [related] info[rmation] [(in|on|from) [the] server list]", (c, a) -> ServerListState.hideAll(true));
        effect("(show|reveal) [all] player [related] info[rmation] [(in|to|on|from) [the] server list]", (c, a) -> { ServerListState.hideAll(false); });
        cond("%players% (is|are) hidden (in|on|from) [the] server list", (c, a) -> {
            List<ServerPlayer> l = Mc.of(a[0], c, ServerPlayer.class);
            if (l.isEmpty()) return false;
            for (ServerPlayer p : l) if (!ServerListState.isHidden(p.getUUID())) return false;
            return true;
        });


        // ---- native Skript effects that were missing
        effect("message %strings%", (c, a) -> {
            var t = Mc.text(Types.join(a[0].all(c)));
            for (Object o : Mc.targets(null, c)) Mc.send(o, t);
        });
        effect("spawn %number% of %entitytype%[ at %location%]", (c, a) -> {
            Mc.Loc l = a[2] == null ? Mc.locOf(c.get("player")) : Mc.needLoc(a[2], c);
            if (l == null) throw new SkriptException("No location to spawn at");
            int n = (int) Math.max(0, Math.min(1000, Mc.num(a[0], c, 1)));
            for (int i = 0; i < n; i++) spawnOne(c, (EntityType<?>) a[1].one(c), l);
        });
        effect("shoot %entitytype% [from %objects%] [(at|with) (speed|velocity) %number%]", (c, a) -> shoot(c, a[0], a[1], a[2]));
        effect("(make|let) %objects% shoot %entitytype% [(at|with) (speed|velocity) %number%]", (c, a) -> shoot(c, a[1], a[0], a[2]));
        EntrySections.registerCatalog("shoot %entitydatas% [from %livingentities/locations%] [(at|with) (speed|velocity) %-number%] [%-direction%]",
                "shoot %entitydatas% from %livingentities/locations% with (speed|velocity) %number% %direction%", (c, a, e, src) -> shoot(c, a[0], a[1], a[2]));
        EntrySections.registerCatalog("(make|let) %livingentities/locations% shoot %entitydatas% [(at|with) (speed|velocity) %-number%] [%-direction%]",
                "(make|let) %livingentities/locations% shoot %entitydatas% with (speed|velocity) %number% %direction%", (c, a, e, src) -> shoot(c, a[1], a[0], a[2]));
        for (String p : List.of("shoot %entitydatas% from %livingentities/locations% with (speed|velocity) %number%",
                "shoot %entitydatas% from %livingentities/locations%",
                "shoot %entitydatas% with (speed|velocity) %number%", "shoot %entitydatas%"))
            EntrySections.register(p, (c, a, e) -> shoot(c, a[0], a.length > 1 ? a[1] : null, a.length > 2 ? a[2] : null));
        for (String p : List.of("(make|let) %livingentities/locations% shoot %entitydatas% with (speed|velocity) %number%",
                "(make|let) %livingentities/locations% shoot %entitydatas%"))
            EntrySections.register(p, (c, a, e) -> shoot(c, a[1], a[0], a.length > 2 ? a[2] : null));
        effect("eject [all] [the] passengers of %entities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) e.ejectPassengers(); });
        effect("eject %entities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) e.ejectPassengers(); });
        effect("close %players%'[s] inventory", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.closeContainer(); });

        event("item despawn", "(item[ ][stack]|[item] %-itemtypes%) despawn[ing]", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("item"), a[0].all(c)));
        event("item despawn", "item[ ][stack] despawn[ing] [[of] %-itemtypes%]", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("item"), a[0].all(c)));
    }

    private static Entity spawnOne(Ctx c, EntityType<?> type, Mc.Loc l) {
        Entity e = Mc.createEntity(type, l.level(), EntitySpawnReason.COMMAND);
        if (e == null) throw new SkriptException("Can't spawn that");
        if (!Limits.allowSpawn()) throw new SkriptException("Too many entities spawned this tick (limit " + Limits.maxSpawnsPerTick + ")");
        e.setPos(l.x(), l.y(), l.z());
        l.level().addFreshEntity(e);
        Mc.lastSpawned = e;
        c.ev.put("entity", e);
        return e;
    }

    /** `shoot <type> from <shooters>`: shooters may be living entities (fired from their eyes along their look direction) or locations. */
    private static void shoot(Ctx c, Expr type, Expr from, Expr speedExpr) {
        double speed = Math.max(0, Math.min(20, speedExpr == null ? 3 : Mc.num(speedExpr, c, 3)));
        List<Object> shooters = from == null ? Mc.targets(null, c) : from.all(c);
        if (shooters.isEmpty() && c.get("player") != null) shooters = List.of(c.get("player"));
        for (Object s : shooters) {
            Vec3 pos, dir; LivingEntity owner = null;
            if (s instanceof LivingEntity l) { owner = l; pos = l.getEyePosition(); dir = l.getLookAngle(); }
            else if (s instanceof Mc.Loc loc) {
                double yaw = Math.toRadians(loc.yaw()), pitch = Math.toRadians(loc.pitch());
                pos = new Vec3(loc.x(), loc.y(), loc.z());
                dir = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
            } else continue;
            Mc.Loc at = new Mc.Loc(owner != null ? Mc.lvl(owner) : ((Mc.Loc) s).level(), pos.x, pos.y, pos.z, 0, 0);
            for (Object t : type.all(c)) {
                if (!(t instanceof EntityType<?> et)) continue;
                Entity e = spawnOneAt(c, et, at);
                if (e instanceof Projectile pr) { if (owner != null) pr.setOwner(owner); pr.shoot(dir.x, dir.y, dir.z, (float) speed, 0f); }
                else { e.setDeltaMovement(dir.scale(speed)); e.needsSync = true; e.syncVelocity = true; }
            }
        }
    }
    private static Entity spawnOneAt(Ctx c, EntityType<?> et, Mc.Loc l) { return spawnOne(c, et, l); }

    /** Fabric hook: an item entity that is discarded after living its full lifespan despawned (as opposed to being picked up or merged). */
    public static void registerHooks() {
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (!(entity instanceof ItemEntity item) || !Bus.has("item despawn")) return;
            if (entity.getRemovalReason() != Entity.RemovalReason.DISCARDED || item.getAge() < ITEM_LIFESPAN - 1) return;
            Bus.fire("item despawn", c -> c.set("item", item.getItem().copy()).set("entity", item).set("world", world).set("location", Mc.loc(entity)));
        });
    }
}
