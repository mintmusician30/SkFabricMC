package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Batch 18, Minecraft-facing (source only; NOT compiled against 26.3 jars, NOT run in game). Best-guess API names, reflective where unsure:
 * 002-01 stop sneezing, 034 zombify/unzombify, 072-01 restart server, 078 grow tree variants, 126 respawn anchors, 127-02 / 155-01/03 negations,
 * events: equipment slot change (polled), item damage, enderman anger, villager career change, slime split (new void-method mixins).
 */
public final class PumpkinBatch18Minecraft {
    private PumpkinBatch18Minecraft() {}

    private static final Map<UUID, Map<EquipmentSlot, ItemStack>> LAST_EQ = new HashMap<>();

    private static List<LivingEntity> living(Expr e, Ctx c) { return Mc.of(e, c, LivingEntity.class); }
    private static boolean lids(Ctx c, Expr[] a, boolean wantOpen) {
        List<Object> bs = a[0].all(c);
        if (bs.isEmpty()) return false;
        for (Object o : bs) {
            if (!(o instanceof Mc.Blk b)) return false;
            var st = b.state();
            if (!st.hasProperty(BlockStateProperties.OPEN) || st.getValue(BlockStateProperties.OPEN) != wantOpen) return false;
        }
        return true;
    }
    private static boolean hiddenFor(Ctx c, Expr[] a) {
        List<Entity> es = Mc.entities(a[0], c); List<ServerPlayer> vs = Mc.of(a[1], c, ServerPlayer.class);
        if (es.isEmpty() || vs.isEmpty()) return false;
        for (Entity e : es) for (ServerPlayer v : vs) if (!e.isInvisibleTo(v)) return false;
        return true;
    }

    @SuppressWarnings("unchecked")
    private static LivingEntity spawnConverted(LivingEntity old, String typeId) {
        net.minecraft.server.level.ServerLevel level = Mc.lvl(old);
        if (level == null) return null;
        var type = Mc.val(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE, typeId);
        if (type == null) return null;
        Entity created = Mc.createEntity(type, level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (!(created instanceof LivingEntity n)) return null;
        n.setPos(old.getX(), old.getY(), old.getZ()); n.setYRot(old.getYRot()); n.setXRot(old.getXRot());
        if (old.getCustomName() != null) n.setCustomName(old.getCustomName());
        if (old instanceof net.minecraft.world.entity.npc.villager.Villager v && n instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv) {
            zv.setVillagerData(v.getVillagerData());
            zv.setVillagerXp(v.getVillagerXp());
        }
        if (old instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv && n instanceof net.minecraft.world.entity.npc.villager.Villager v) {
            v.setVillagerData(zv.getVillagerData());
            v.setVillagerXp(zv.getVillagerXp());
        }
        old.discard();
        level.addFreshEntity(n);
        return n;
    }
    private static void zombify(LivingEntity e) {
        if (e instanceof net.minecraft.world.entity.npc.villager.Villager v) {
            if (spawnConverted(v, "zombie_villager") == null) throw new SkriptException("Could not convert villager to zombie villager");
            return;
        }
        if (e instanceof net.minecraft.world.entity.monster.piglin.Piglin p) {
            if (spawnConverted(p, "zombified_piglin") == null) throw new SkriptException("Could not convert piglin to zombified piglin");
            return;
        }
        Object r = Mc.tryInvoke(e, "zombify");
        if (r == null) throw new SkriptException("This entity cannot be zombified");
    }
    private static void unzombify(LivingEntity e, int ticks) {
        if (e instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv) {
            if (ticks <= 0) {
                if (spawnConverted(zv, "villager") == null) throw new SkriptException("Could not convert zombie villager to villager");
            } else {
                zv.setVillagerConversionTime(ticks);
            }
            return;
        }
        Object r = Mc.tryInvoke(e, "startConverting", null, ticks);
        if (r == null) throw new SkriptException("This entity cannot be unzombified");
    }

    public static void register() {
        // 002-01: the "start" half already exists in Batch15; this adds the stop half through the same panda method family
        effectDetailed("force %livingentities% to (:start|stop) sneezing", (c, a, s) -> {
            boolean start = s.toLowerCase(Locale.ROOT).contains(" to start sneezing");
            for (LivingEntity e : living(a[0], c)) if (e instanceof net.minecraft.world.entity.animal.panda.Panda pd) pd.sneeze(start);
        });

        // 034: zombify / unzombify (villager <-> zombie villager, piglin -> zombified piglin)
        effect("zombify %livingentities%", (c, a) -> { for (LivingEntity e : living(a[0], c)) zombify(e); });
        effect("unzombify %livingentities% [(in|after) %-timespan%]", (c, a) -> {
            long ticks = a.length > 1 && a[1] != null ? Math.max(0L, (long) (Mc.num(a[1], c, 0) * 20.0)) : 0L;
            for (LivingEntity e : living(a[0], c)) unzombify(e, (int) Math.min(Integer.MAX_VALUE, ticks));
        });

        // 072-01
        effect("restart [the] server", (c, a) -> {
            if (Mc.server == null) throw new SkriptException("The server is not running");
            Mc.server.halt(false);   // vanilla has no restart: this stops it, an external wrapper (systemd, panel) must start it again
        });

        // 078: grow tree (explicit-location forms; delegate to the existing `grow tree of type %treetype% at %location%` handler)
        effectDetailed("(grow|create|generate) [a[n]] tree [of type %-treetype%] at %location%", (c, a, s) -> growTree(c, a[0] == null ? "oak" : Types.str(a[0].one(c)), a[1]));
        effectDetailed("(grow|create|generate) %treetype% at %location%", (c, a, s) -> growTree(c, Types.str(a[0].one(c)), a[1]));

        // 126: respawn anchors work in worlds
        condDetailed("respawn anchors do work in %worlds%", (c, a, s) -> anchors(c, a[0], true));
        condDetailed("respawn anchors (don't|do not) work in %worlds%", (c, a, s) -> anchors(c, a[0], false));

        // 127-02, 155-01/03 negations
        condDetailed("%entities% (is|are)(n't| not) [visible|:invisible] for %players%", (c, a, s) -> {
            boolean saidInvisible = s.toLowerCase(Locale.ROOT).contains("invisible for");
            return saidInvisible ? !hiddenFor(c, a) : hiddenFor(c, a);   // "isn't visible" = hidden; "isn't invisible" = visible
        });
        condDetailed("[the] lid[s] of %blocks% (isn't|is not|aren't|are not) (open[ed]|close[d])", (c, a, s) -> !lids(c, a, s.toLowerCase(Locale.ROOT).contains("open")));
        condDetailed("%blocks%'[s] lid[s] (isn't|is not|aren't|are not) (open[ed]|close[d])", (c, a, s) -> !lids(c, a, s.toLowerCase(Locale.ROOT).contains("open")));

        // events (hooks: GenItemDamageMixin, GenVillagerCareerMixin; equipment change is polled)
        event("item damage", "item damag(e|ing)", a -> null);
        event("villager career change", "villager career chang(e[d]|ing)", a -> null);
        event("equipment change", "[player] %equipmentslot% change[d]", a -> c -> Objects.equals(String.valueOf(c.get("slot")).toLowerCase(Locale.ROOT), Types.str(a[0].one(c)).toLowerCase(Locale.ROOT)));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 5 != 0 || !Bus.has("equipment change")) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                Map<EquipmentSlot, ItemStack> prev = LAST_EQ.computeIfAbsent(p.getUUID(), k -> new EnumMap<>(EquipmentSlot.class));
                for (EquipmentSlot s : EquipmentSlot.values()) {
                    ItemStack now = p.getItemBySlot(s);
                    ItemStack was = prev.get(s);
                    if (was != null && !ItemStack.matches(was, now)) {
                        String slot = s.getName();
                        Bus.fire("equipment change", ctx -> { ctx.set("player", p).set("slot", slot).set("event-player", p); });
                    }
                    prev.put(s, now.copy());
                }
            }
        });
    }

    private static boolean anchors(Ctx c, Expr worlds, boolean want) {
        List<Object> ws = worlds.all(c);
        if (ws.isEmpty()) return false;
        for (Object o : ws) {
            if (!(o instanceof net.minecraft.server.level.ServerLevel w)) return false;
            Object r = Mc.tryInvoke(w.dimensionType(), "respawnAnchorWorks");
            if ((r instanceof Boolean b && b) != want) return false;
        }
        return true;
    }
    private static void growTree(Ctx c, String type, Expr locE) { growTree(type, Mc.needLoc(locE, c)); }
    /** Grows a sapling of the given tree type at the location (shared with the direction-aware tree syntax in AdditionalMinecraft). */
    static void growTree(String type, Loc l) {
        net.minecraft.world.item.Item sap = Mc.val(net.minecraft.core.registries.BuiltInRegistries.ITEM, type.toLowerCase(Locale.ROOT).replace(' ', '_') + "_sapling");
        if (!(sap instanceof net.minecraft.world.item.BlockItem bi)) throw new SkriptException("Unknown tree type: " + type);
        l.level().setBlock(l.pos(), bi.getBlock().defaultBlockState(), 3);
        for (int i = 0; i < 30 && l.level().getBlockState(l.pos()).getBlock() == bi.getBlock(); i++)
            net.minecraft.world.item.BoneMealItem.growCrop(new ItemStack(net.minecraft.world.item.Items.BONE_MEAL), l.level(), l.pos());
    }
}
