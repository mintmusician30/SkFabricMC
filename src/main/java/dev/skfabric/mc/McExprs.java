package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.*;

import static dev.skfabric.engine.Syntax.expr;

public final class McExprs {
    private McExprs() {}

    /** Titles for script-made chest inventories (SimpleContainer has no name of its own). */
    public static final Map<Object, String> TITLES = Collections.synchronizedMap(new WeakHashMap<>());

    public static void register() {
        expr("(all|online|every) players", a -> c -> new ArrayList<>(Mc.online()));
        expr("players", a -> c -> new ArrayList<>(Mc.online()));
        expr("players in %world%", a -> c -> { List<Object> r = new ArrayList<>(); for (Object w : a[0].all(c)) if (w instanceof ServerLevel l) r.addAll(l.players()); return r; });
        expr("all worlds", a -> c -> { List<Object> r = new ArrayList<>(); for (ServerLevel l : Mc.server.getAllLevels()) r.add(l); return r; });
        expr("entities in %world%", a -> c -> { List<Object> r = new ArrayList<>(); for (Object w : a[0].all(c)) if (w instanceof ServerLevel l) for (Entity e : l.getAllEntities()) r.add(e); return r; });
        // Compatibility with Fabric.SK's radius-loop form: `loop entities in radius 8 of location of player:`.
        expr("entities in radius %number% of %location%", a -> c -> {
            Loc center = Mc.needLoc(a[1], c);
            double radius = Math.max(0, Math.min(512, Mc.num(a[0], c, 0)));
            double radiusSq = radius * radius;
            List<Object> found = new ArrayList<>();
            for (Entity entity : center.level().getAllEntities()) {
                if (entity.distanceToSqr(center.x(), center.y(), center.z()) <= radiusSq) found.add(entity);
            }
            return found;
        });
        expr("[(all [[of] the]|the)] blocks in radius %number% [(of|around) %location%]", a -> Expr.fn(c -> {
            Loc center = null;
            if (a.length > 1 && a[1] != null) center = Mc.needLoc(a[1], c);
            else {
                center = Mc.locOf(c.get("location"));
                if (center == null && c.get("player") != null) center = Mc.locOf(c.get("player"));
                if (center == null) { var online = Mc.online(); if (!online.isEmpty()) center = Mc.loc(online.get(0)); }
                if (center == null) throw new SkriptException("Expected a location");
            }
            int r = (int) Math.max(0, Math.min(16, Mc.num(a[0], c, 0)));
            List<Object> out = new ArrayList<>();
            BlockPos origin = center.pos();
            for (BlockPos p : BlockPos.betweenClosed(origin.offset(-r, -r, -r), origin.offset(r, r, r))) {
                if (p.distSqr(origin) <= (double) r * r + 0.5) out.add(new Blk(center.level(), p.immutable()));
            }
            return out;
        }));
        expr("max[imum] players", a -> Expr.fn(c -> (double) Mc.server.getMaxPlayers()));
        expr("server motd", a -> Expr.fn(c -> Mc.server.getMotd()));
        expr("(player|offline player) named %string%", a -> Expr.fn(c -> Mc.player(Mc.str(a[0], c))));
        expr("world named %string%", a -> Expr.fn(c -> Mc.world(Mc.str(a[0], c))));
        expr("console", a -> Expr.constant(Mc.CONSOLE));
        expr("potion duration of %livingentity% for %statuseffect%", a -> Expr.fn(c -> {
            Object target = a[0].one(c);
            if (!(target instanceof net.minecraft.world.entity.LivingEntity living)) return 0d;
            @SuppressWarnings("unchecked") net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> type =
                    (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>) a[1].one(c);
            var active = living.getEffect(type);
            return active == null ? 0d : (double) active.getDuration();
        }));
        expr("potion tier of %livingentity% for %statuseffect%", a -> Expr.fn(c -> {
            Object target = a[0].one(c);
            if (!(target instanceof net.minecraft.world.entity.LivingEntity living)) return 0d;
            @SuppressWarnings("unchecked") net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> type =
                    (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>) a[1].one(c);
            var active = living.getEffect(type);
            return active == null ? 0d : (double) (active.getAmplifier() + 1);
        }));

        expr("persistent data %string% of %itemstack%", a -> Expr.fn(c -> {
            Object value = a[1].one(c);
            if (!(value instanceof net.minecraft.world.item.ItemStack stack) || stack.isEmpty()) return null;
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) return null;
            String key = "skfabric:" + Mc.str(a[0], c);
            return data.copyTag().contains(key) ? data.copyTag().getString(key) : null;
        }));

        expr("location at %number%, %number%, %number%[ in [the] world %string%]", a -> Expr.fn(c -> {
            ServerLevel w = a[3] == null ? Mc.overworld() : Mc.world(Types.str(a[3].one(c)));
            if (w == null) w = Mc.overworld();
            return new Loc(w, Mc.num(a[0], c, 0), Mc.num(a[1], c, 0), Mc.num(a[2], c, 0), 0, 0);
        }));
        expr("%location% offset by %number%, %number%, %number%", a -> Expr.fn(c -> Mc.needLoc(a[0], c).add(Mc.num(a[1], c, 0), Mc.num(a[2], c, 0), Mc.num(a[3], c, 0))));
        expr("(location|block) above %location%", a -> Expr.fn(c -> Mc.needLoc(a[0], c).add(0, 1, 0)));
        expr("(location|block) below %location%", a -> Expr.fn(c -> Mc.needLoc(a[0], c).add(0, -1, 0)));
        expr("block at %location%", a -> Expr.fn(c -> { Loc l = Mc.needLoc(a[0], c); return new Blk(l.level(), l.pos()); }));
        expr("target block of %player%", a -> Expr.fn(c -> {
            ServerPlayer p = Mc.players(a[0], c).stream().findFirst().orElse(null);
            if (p == null) return null;
            HitResult h = p.pick(5.0, 1.0f, false);
            return h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK ? new Blk(Mc.lvl(p), b.getBlockPos()) : null;
        }));
        expr("distance between %location% and %location%", a -> Expr.fn(c -> {
            Loc x = Mc.locOf(a[0].one(c)), y = Mc.locOf(a[1].one(c));
            if (x == null || y == null) throw new SkriptException("Expected a location");
            return x.vec().distanceTo(y.vec());
        }));
        expr("[a[n] ]chest inventory with %number% rows[ named %string%]", a -> Expr.fn(c -> {
            SimpleContainer cont = new SimpleContainer(9 * (int) Math.max(1, Math.min(6, Mc.num(a[0], c, 3))));
            if (a[1] != null) TITLES.put(cont, Mc.str(a[1], c));
            return cont;
        }));
        // Script GUI navigation state is one-based and isolated per player.
        expr("GUI page of %player%", a -> Expr.fn(c -> {
            Object target = a[0].one(c);
            if (!(target instanceof net.minecraft.server.level.ServerPlayer player)) return 1d;
            return (double) McEffects.GUI_PAGE.getOrDefault(player.getUUID(), 1);
        }));

        // One-based pagination helpers. The returned page is a detached, immutable snapshot.
        expr("page %number% of %objects% with %number% entries", a -> Expr.fn(c -> {
            List<Object> source = a[1].all(c);
            int pageSize = Math.max(1, Math.min(54, (int) Mc.num(a[2], c, 9)));
            int pages = Math.max(1, (source.size() + pageSize - 1) / pageSize);
            int page = Math.max(1, Math.min(pages, (int) Mc.num(a[0], c, 1)));
            int from = Math.min(source.size(), (page - 1) * pageSize);
            return new ArrayList<>(source.subList(from, Math.min(source.size(), from + pageSize)));
        }));
        expr("number of pages for %objects% with %number% entries", a -> Expr.fn(c -> {
            int size = Math.max(1, Math.min(54, (int) Mc.num(a[1], c, 9)));
            return (double) Math.max(1, (a[0].all(c).size() + size - 1) / size);
        }));
        expr("first index of page %number% with %number% entries", a -> Expr.fn(c ->
                (double) ((Math.max(1, (int) Mc.num(a[0], c, 1)) - 1) * Math.max(1, Math.min(54, (int) Mc.num(a[1], c, 9))) + 1)));
        expr("last index of page %number% in %objects% with %number% entries", a -> Expr.fn(c -> {
            int size = Math.max(1, Math.min(54, (int) Mc.num(a[2], c, 9)));
            int from = (Math.max(1, (int) Mc.num(a[0], c, 1)) - 1) * size;
            return (double) Math.min(a[1].all(c).size(), from + size);
        }));
    }
}
