package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Batch 19, Minecraft-facing (source only; NOT compiled against 26.3 jars, NOT run in game). Best-guess method names, all reflective via Mc.tryInvoke
 * (a wrong name makes the effect do nothing instead of crashing) and all new mixins use require=0 on void methods:
 * 003 warden disturbance, 013 goat ram, 015/021/036 beehive storage, events 381 leash, 407 plates/tripwire, 451 spawn change, 474 sponge,
 * 475 enchant prepare, 507 dispense, 510 crafting prepare, 374 vehicle entity collision.
 */
public final class PumpkinBatch19Minecraft {
    private PumpkinBatch19Minecraft() {}

    private static List<LivingEntity> living(Expr e, Ctx c) { return Mc.of(e, c, LivingEntity.class); }

    public static void register() {
        // 003: warden disturbance at a location
        effect("make %livingentities% sense [a[n]] disturbance at %location%", (c, a) -> {
            Loc l = Mc.needLoc(a[1], c);
            for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.monster.warden.Warden w) net.minecraft.world.entity.monster.warden.WardenAi.setDisturbanceLocation(w, net.minecraft.core.BlockPos.containing(l.x(), l.y(), l.z()));
        });
        // 013: goat ram
        effect("make %livingentities% ram %livingentity%", (c, a) -> ram(a, c));
        effect("force %livingentities% to ram %livingentity%", (c, a) -> ram(a, c));
        // 015/021/036: beehive storage
        effect("(release|evict) [the] (stored entities|entity storage) of %blocks% [for %-timespan%]", (c, a) -> {
            for (Object o : a[0].all(c)) if (o instanceof Blk b) {
                Object be = b.level().getBlockEntity(b.pos());
                if (be != null) if (be instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity hive) hive.emptyAllLivingFromHive(null, b.state(), net.minecraft.world.level.block.entity.BeehiveBlockEntity.BeeReleaseStatus.EMERGENCY);
            }
        });
        effect("(add|insert) %livingentities% [in]to [the] (stored entities|entity storage) of %blocks%", (c, a) -> {
            for (Object o : a[1].all(c)) if (o instanceof Blk b) {
                Object be = b.level().getBlockEntity(b.pos());
                if (be != null) for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.bee.Bee bee && be instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity hive) hive.addOccupant(bee);
            }
        });

        // events (hooks in Gen*Mixin; unverified targets)
        event("leash", "[:player] leash[ing] [of %-entitydatas%]", a -> a.length == 0 || a[0] == null ? null : c -> Mc.entityMatches(c.get("entity"), a[0].all(c)));
        event("unleash", "[:player] unleash[ing] [of %-entitydatas%]", a -> a[0] == null ? null : c -> Mc.entityMatches(c.get("entity"), a[0].all(c)));
        event("pressure plate", "[step[ping] on] [a[n]] [pressure] plate", a -> null);
        event("tripwire", "(trip|[step[ping] on] [a[n]] tripwire)", a -> null);
        event("world spawn change", "[world] spawn change", a -> null);
        event("sponge absorb", "sponge absorb", a -> null);
        event("enchant prepare", "[item] enchant prepare", a -> null);
        event("dispense", "dispens(e|ing) [[of] %-itemtypes%]", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("item"), a[0].all(c)));
        event("craft prepare", "[player] (preparing|beginning) craft[ing] [[of] %-itemtypes%]", a -> null);
        event("block ignite", "[block] ignit(e|ion)", a -> null);
        event("portal create", "portal creat(e|ion)", a -> null);
        event("item merge", "(item[ ][stack]|[item] %-itemtypes%) merg(e|ing)", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("entity"), a[0].all(c)));
        event("item merge", "item[ ][stack] merg(e|ing) [[of] %-itemtypes%]", a -> a[0] == null ? null : c -> Mc.itemMatches(c.get("entity"), a[0].all(c)));
        event("zombie break door", "zombie break[ing] [a[n]] [wood[en]] door", a -> null);
        event("send commands list", "send[ing] [of [the]] [server] command[s] list", a -> null);
        event("vehicle entity collision", "vehicle (collision|entity collision) [(with|of) [a[n]] %-entitydatas%]", a -> null);
    }

    private static void ram(Expr[] a, Ctx c) {
        Object t = a[1].one(c);
        for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.goat.Goat g && t instanceof LivingEntity target) g.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.RAM_TARGET, target.position());
    }
}
