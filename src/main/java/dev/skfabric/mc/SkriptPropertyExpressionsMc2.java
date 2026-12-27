package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import static dev.skfabric.engine.SkriptPropertyParity.add;

/** More Skript property expressions: villagers, projectiles, mounts, block entities, offline players and items. */
public final class SkriptPropertyExpressionsMc2 {
    private SkriptPropertyExpressionsMc2() {}
    private static Object n(double d) { return d; }
    private static double num(Object v) { return Types.toNum(v); }

    private static Object field(Object o, String name) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ }
        }
        return null;
    }
    private static void setField(Object o, String name, Object v) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); f.set(o, v); return; } catch (ReflectiveOperationException | RuntimeException e) { /* next */ }
        }
    }
    private static BlockEntity be(Object o) { return o instanceof Blk b ? b.level().getBlockEntity(b.pos()) : null; }

    public static void register() {
        // ---- villagers
        add("villager level", o -> o instanceof Villager v ? n(v.getVillagerData().level()) : null, null);
        add("villager experience", o -> o instanceof Villager v ? n(v.getVillagerXp()) : null, (o, x) -> { if (o instanceof Villager v && x != null) v.setVillagerXp((int) num(x)); });
        add("villager profession", o -> o instanceof Villager v ? v.getVillagerData().profession().getRegisteredName() : null, null);
        add("villager type", o -> o instanceof Villager v ? v.getVillagerData().type().getRegisteredName() : null, null);

        // ---- mounts, ageables, mobs
        add("domestication level", o -> o instanceof AbstractHorse h ? n(h.getTemper()) : null, (o, v) -> { if (o instanceof AbstractHorse h && v != null) h.setTemper((int) num(v)); });
        add("maximum domestication level|max domestication level", o -> o instanceof AbstractHorse h ? n(h.getMaxTemper()) : null, null);
        add("age", o -> o instanceof net.minecraft.world.entity.AgeableMob a ? new Types.Timespan(a.getAge()) : o instanceof Entity e ? new Types.Timespan(e.tickCount) : null,
                (o, v) -> { if (o instanceof net.minecraft.world.entity.AgeableMob a && v instanceof Types.Timespan t) a.setAge((int) t.ticks()); });
        add("explosive yield|explosive radius|explosive size|explosive power", o -> o instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball f ? (field(f, "explosionPower") instanceof Integer i ? n(i) : n(1))
                : o instanceof net.minecraft.world.entity.item.PrimedTnt ? n(4) : null,
                (o, v) -> { if (o instanceof net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball f && v != null) setField(f, "explosionPower", (int) num(v)); });

        // ---- projectiles
        add("arrow knockback strength", o -> o instanceof AbstractArrow a ? (field(a, "knockback") instanceof Number x ? n(x.doubleValue()) : n(0)) : null, null);
        add("arrow pierce level", o -> o instanceof AbstractArrow a ? n(a.getPierceLevel()) : null, null);
        add("projectile critical state|projectile critical ability|projectile critical mode|arrow critical state|arrow critical ability|arrow critical mode",
                o -> o instanceof AbstractArrow a ? (Object) a.isCritArrow() : null, (o, v) -> { if (o instanceof AbstractArrow a) a.setCritArrow(v instanceof Boolean b ? b : "true".equals(Types.str(v))); });

        // ---- players
        add("compass target", o -> o instanceof ServerPlayer p && p.level() instanceof net.minecraft.server.level.ServerLevel l && l.getRespawnData() != null ? new Mc.Loc(l, l.getRespawnData().pos().getX(), l.getRespawnData().pos().getY(), l.getRespawnData().pos().getZ(), 0, 0) : null, null);
        add("cursor slot", o -> o instanceof Player p ? p.containerMenu.getCarried() : null, (o, v) -> { if (o instanceof ServerPlayer p && v instanceof ItemStack s) p.containerMenu.setCarried(s.copy()); });

        // ---- anvils
        add("repair cost|anvil repair cost|anvil item repair cost", o -> o instanceof net.minecraft.world.inventory.AnvilMenu m ? n(m.getCost()) : null,
                (o, v) -> { if (o instanceof net.minecraft.world.inventory.AnvilMenu m && v != null) { Mc.tryInvoke(field(m, "cost"), "set", (int) num(v)); } });

        // ---- block entities
        add("maximum charges|max charges|charges|charge", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.RESPAWN_ANCHOR_CHARGES)
                ? n(b.level().getBlockState(b.pos()).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.RESPAWN_ANCHOR_CHARGES)) : null,
                (o, v) -> { if (o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.RESPAWN_ANCHOR_CHARGES) && v != null)
                    b.level().setBlock(b.pos(), b.level().getBlockState(b.pos()).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.RESPAWN_ANCHOR_CHARGES, (int) Math.max(0, Math.min(4, num(v)))), 3); });
        add("honey level", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL_HONEY)
                ? n(b.level().getBlockState(b.pos()).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL_HONEY)) : null,
                (o, v) -> { if (o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL_HONEY) && v != null)
                    b.level().setBlock(b.pos(), b.level().getBlockState(b.pos()).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL_HONEY, (int) Math.max(0, Math.min(5, num(v)))), 3); });
        add("sea pickles|sea pickle count|sea pickle amount|sea pickles count|sea pickles amount", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.PICKLES)
                ? n(b.level().getBlockState(b.pos()).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PICKLES)) : null,
                (o, v) -> { if (o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.PICKLES) && v != null)
                    b.level().setBlock(b.pos(), b.level().getBlockState(b.pos()).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PICKLES, (int) Math.max(1, Math.min(4, num(v)))), 3); });
        add("beacon effect range", o -> be(o) instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity bc && field(bc, "levels") instanceof Integer lv ? n(lv * 10 + 10) : null, null);
        add("stored entity count", o -> be(o) instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity h ? n(h.getOccupantCount()) : null, null);
        add("maximum stored entity count|max stored entity count|maximum entity count|max entity count", o -> be(o) instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity ? n(3) : null, null);
        add("resonating time|resonate time", o -> be(o) instanceof net.minecraft.world.level.block.entity.BellBlockEntity bl && field(bl, "resonationTicks") instanceof Integer t ? new Types.Timespan(t) : null, null);
        add("primary beacon effect", o -> be(o) instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity bc && field(bc, "primaryPower") instanceof net.minecraft.core.Holder<?> h ? h.getRegisteredName() : null, null);
        add("secondary beacon effect", o -> be(o) instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity bc && field(bc, "secondaryPower") instanceof net.minecraft.core.Holder<?> h ? h.getRegisteredName() : null, null);

        // ---- items
        add("item flags", o -> o instanceof ItemStack s ? s.getComponents().keySet().stream().map(Object::toString).sorted().collect(java.util.stream.Collectors.toList()) : null, null);
        add("spawn egg entity", o -> o instanceof ItemStack s && s.getItem() instanceof net.minecraft.world.item.SpawnEggItem ? s.getItem().toString() : null, null);
    }

}
