package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Batch 17, Minecraft-facing (source only; NOT compiled against 26.3 jars, NOT run in game): direction offsets on real locations,
 * drops of blocks (347), step-on (379-01), vehicle move (499-01), attack attempt filter (390-02), riptide (473-01), bat sleep (501-01).
 */
public final class PumpkinBatch17Minecraft {
    private PumpkinBatch17Minecraft() {}

    private static final Map<UUID, BlockPos> LAST_STEP = new HashMap<>();
    private static final Map<UUID, Vec3> LAST_VEHICLE = new HashMap<>();

    public static void register() {
        PumpkinBatch17.shift = (o, dx, dy, dz) -> { Loc l = Mc.locOf(o); return l == null ? null : l.add(dx, dy, dz); };

        // Record 347: what breaking the block would drop, optionally with a tool and as an entity.
        expr("[(all|the|all [of] the)] drops of %blocks% [(using|with) %-itemtype% [(as %-entity%)]]", a -> dropsExpr(a));
        expr("%blocks%'s drops [(using|with) %-itemtype% [(as %-entity%)]]", a -> dropsExpr(a));

        event("attack attempt", "attempt[ing] to attack %entitydatas%", a -> c -> Mc.entityMatches(c.get("entity"), a[0].all(c)));   // hook: McEvents AttackEntityCallback
        event("riptide", "[use of] riptide [enchant[ment]]", a -> null);
        event("bat toggle sleep", "bat toggle sleep", a -> null);
        event("step", "(step|walk)[ing] (on|over) %itemtypes%", a -> c -> Mc.itemMatches(c.get("block"), a[0].all(c)));
        event("vehicle move", "vehicle move", a -> null);

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            boolean step = Bus.has("step"), veh = Bus.has("vehicle move");
            if (!step && !veh) { LAST_STEP.clear(); LAST_VEHICLE.clear(); return; }
            for (ServerPlayer p : Mc.online()) {
                ServerLevel lv = Mc.lvl(p);
                if (lv == null) continue;
                if (step && p.onGround()) {
                    BlockPos below = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
                    BlockPos prev = LAST_STEP.put(p.getUUID(), below);
                    if (prev != null && !prev.equals(below)) Bus.fire("step", c -> c.set("player", p).set("block", new Blk(lv, below)).set("world", lv));
                }
                Entity v = p.getVehicle();
                if (veh && v != null) {
                    Vec3 now = v.position(), before = LAST_VEHICLE.put(v.getUUID(), now);
                    if (before != null && before.distanceToSqr(now) > 1.0E-4) Bus.fire("vehicle move", c -> c.set("player", p).set("entity", v).set("vehicle", v).set("world", lv));
                }
            }
        });
    }

    private static Expr dropsExpr(Expr[] a) {
        return new Expr() {
            public boolean isList() { return true; }
            public List<Object> all(Ctx c) {
                ItemStack tool = a[1] == null ? ItemStack.EMPTY : Mc.stackOf(a[1].one(c));
                Entity by = a.length > 2 && a[2] != null && a[2].one(c) instanceof Entity e ? e : null;
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    if (!(o instanceof Blk b)) continue;
                    BlockState st = b.state();
                    out.addAll(Block.getDrops(st, b.level(), b.pos(), b.level().getBlockEntity(b.pos()), by, tool));
                }
                return out;
            }
        };
    }
}
