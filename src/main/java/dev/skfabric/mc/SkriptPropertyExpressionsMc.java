package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Skript property expressions ("X of Y" / "Y's X") for entities, players, worlds, items and locations. */
public final class SkriptPropertyExpressionsMc {
    private SkriptPropertyExpressionsMc() {}

    private static Object n(double d) { return d; }
    private static String beaconEffect(Blk b, String which) {
        if (!(b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity be)) return null;
        Object holder = field(be, which);
        return holder instanceof net.minecraft.core.Holder<?> h ? h.unwrapKey().map(k -> k.identifier().toString()).orElse(null) : null;
    }
    private static Object field(Object o, String name) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* try superclass */ }
        }
        return null;
    }
    private static double num(Object v) { return Types.toNum(v); }
    private static boolean bool(Object v) { return v instanceof Boolean b ? b : "true".equalsIgnoreCase(Types.str(v)); }

    public static void register() {
        // ---- entities
        add("velocity|velocities", o -> o instanceof Entity e ? new Types.Vector(e.getDeltaMovement().x, e.getDeltaMovement().y, e.getDeltaMovement().z) : null,
                (o, v) -> { if (o instanceof Entity e && v instanceof Types.Vector x) { e.setDeltaMovement(x.x(), x.y(), x.z()); e.needsSync = true; } });
        add("vehicle|vehicles", o -> o instanceof Entity e ? e.getVehicle() : null, null);
        add("gravity", o -> o instanceof Entity e ? (Object) !e.isNoGravity() : null, (o, v) -> { if (o instanceof Entity e) e.setNoGravity(!bool(v)); });
        add("glowing", o -> o instanceof Entity e ? (Object) e.hasGlowingTag() : null, (o, v) -> { if (o instanceof Entity e) e.setGlowingTag(bool(v)); });
        add("fallen distance|fall distance|fallen height|fall height", o -> o instanceof Entity e ? n(e.fallDistance) : null, (o, v) -> { if (o instanceof Entity e) e.fallDistance = num(v); });
        add("freeze time", o -> o instanceof Entity e ? new Types.Timespan(e.getTicksFrozen()) : null, (o, v) -> { if (o instanceof Entity e && v instanceof Types.Timespan t) e.setTicksFrozen((int) t.ticks()); });
        add("maximum freeze time|max freeze time", o -> o instanceof Entity e ? new Types.Timespan(e.getTicksRequiredToFreeze()) : null, null);
        add("time alive|time lived", o -> o instanceof Entity e ? new Types.Timespan(e.tickCount) : null, null);
        add("portal cooldown", o -> o instanceof Entity e ? new Types.Timespan(e.getPortalCooldown()) : null, (o, v) -> { if (o instanceof Entity e && v instanceof Types.Timespan t) e.setPortalCooldown((int) t.ticks()); });
        add("burning time|fire time|burning duration|fire duration", o -> o instanceof Entity e ? new Types.Timespan(Math.max(0, e.getRemainingFireTicks())) : null,
                (o, v) -> { if (o instanceof Entity e && v instanceof Types.Timespan t) e.setRemainingFireTicks((int) t.ticks()); });
        add("pickup delay|pick up delay", o -> o instanceof net.minecraft.world.entity.item.ItemEntity i && field(i, "pickupDelay") instanceof Integer d ? new Types.Timespan(Math.max(0, d)) : null,
                (o, v) -> { if (o instanceof net.minecraft.world.entity.item.ItemEntity i && v instanceof Types.Timespan t) i.setPickUpDelay((int) t.ticks()); });
        add("leash holder|leash holders", o -> o instanceof Mob m ? m.getLeashHolder() : null, null);

        // ---- living entities
        add("ai|artificial intelligence", o -> o instanceof Mob m ? (Object) !m.isNoAi() : null, (o, v) -> { if (o instanceof Mob m) m.setNoAi(!bool(v)); });
        add("remaining air", o -> o instanceof LivingEntity l ? new Types.Timespan(l.getAirSupply()) : null, (o, v) -> { if (o instanceof LivingEntity l && v instanceof Types.Timespan t) l.setAirSupply((int) t.ticks()); });
        add("gliding state|glider state|gliding|glider", o -> o instanceof LivingEntity l ? (Object) l.isFallFlying() : null, null);
        add("head location|head locations|eye location|eye locations|eyes location|eyes locations", o -> {
            if (o instanceof LivingEntity l && l.level() instanceof ServerLevel sl) { Vec3 p = l.getEyePosition(); return new Loc(sl, p.x, p.y, p.z, l.getYRot(), l.getXRot()); }
            return null; }, null);
        add("invulnerability ticks|invincibility ticks|no damage ticks|invulnerability time|invincibility time|no damage time|invulnerability timespan|invincibility timespan|no damage timespan",
                o -> o instanceof LivingEntity l ? new Types.Timespan(l.getInvulnerableTime()) : null, (o, v) -> { if (o instanceof LivingEntity l && v != null) l.setInvulnerableTime(v instanceof Types.Timespan t ? (int) t.ticks() : (int) num(v)); });
        add("last attacker", o -> o instanceof LivingEntity l ? l.getLastHurtByMob() : null, null);
        add("last damage", o -> o instanceof LivingEntity l ? field(l, "lastHurt") instanceof Float f ? n(f) : null : null, null);
        add("last damage cause|last damage reason|last damage type", o -> o instanceof LivingEntity l && l.getLastDamageSource() != null ? l.getLastDamageSource().getMsgId() : null, null);
        add("raised tool|raised item|raised weapon|active tool|active item|active weapon", o -> o instanceof LivingEntity l && l.isUsingItem() ? l.getUseItem() : null, null);
        add("elapsed tool use time|elapsed item use time|elapsed tool usage time|elapsed item usage time", o -> o instanceof LivingEntity l ? new Types.Timespan(l.getTicksUsingItem()) : null, null);
        add("remaining tool use time|remaining item use time|remaining tool usage time|remaining item usage time", o -> o instanceof LivingEntity l ? new Types.Timespan(l.getUseItemRemainingTicks()) : null, null);
        add("most angered entity", o -> o instanceof Mob m ? m.getTarget() : null, null);
        add("creeper maximum fuse ticks|creeper max fuse ticks|maximum fuse ticks|max fuse ticks", o -> o instanceof net.minecraft.world.entity.monster.Creeper c ? n(Mc.tryInvoke(c, "getMaxSwell") instanceof Integer i ? i : 30) : null, null);
        add("carried block|carrying block|carried blockdata|carrying blockdata|carried block data|carrying block data", o -> o instanceof net.minecraft.world.entity.monster.Enderman e ? e.getCarriedBlock() : null,
                (o, v) -> { if (o instanceof net.minecraft.world.entity.monster.Enderman e) e.setCarriedBlock(v instanceof net.minecraft.world.level.block.state.BlockState b ? b : null); });

        // ---- players
        add("walk speed|walking speed|walk-speed|walking-speed", o -> o instanceof Player p ? n(p.getAbilities().getWalkingSpeed() * 5.0) : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) { p.getAbilities().setWalkingSpeed((float) (num(v) / 5.0)); p.onUpdateAbilities(); } });
        add("fly speed|flying speed|flight speed|fly-speed|flying-speed|flight-speed", o -> o instanceof Player p ? n(p.getAbilities().getFlyingSpeed() * 10.0) : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) { p.getAbilities().setFlyingSpeed((float) (num(v) / 10.0)); p.onUpdateAbilities(); } });
        add("fly mode|fly state|flight mode|flight state|flying mode|flying state", o -> o instanceof Player p ? (Object) p.getAbilities().mayfly : null,
                (o, v) -> { if (o instanceof ServerPlayer p) { p.getAbilities().mayfly = bool(v); if (!bool(v)) p.getAbilities().flying = false; p.onUpdateAbilities(); } });
        add("attack cooldown", o -> o instanceof Player p ? n(p.getAttackStrengthScale(0f)) : null, null);
        add("level progress", o -> o instanceof Player p ? n(p.experienceProgress) : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) { p.setExperiencePoints((int) (Math.max(0, Math.min(0.9999, num(v))) * p.getXpNeededForNextLevel())); } });
        add("hotbar slot|hotbar slots|current hotbar slot|currently selected hotbar slot|selected hotbar slot|current hotbar slots", o -> o instanceof Player p ? n(p.getInventory().getSelectedSlot()) : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) p.getInventory().setSelectedSlot((int) Math.max(0, Math.min(8, num(v)))); });
        add("client view distance|client view distances", o -> o instanceof ServerPlayer p ? n(p.requestedViewDistance()) : null, null);
        add("language|locale|game language|game locale|language setting|locale setting|game language setting|game locale setting", o -> o instanceof ServerPlayer p ? p.clientInformation().language() : null, null);
        add("protocol version", o -> o instanceof ServerPlayer p && p.connection != null ? (Object) n(net.minecraft.SharedConstants.getCurrentVersion().protocolVersion()) : null, null);
        add("tablisted players|listed players|tablist players", o -> o instanceof ServerPlayer p && Mc.server != null ? new java.util.ArrayList<Object>(Mc.server.getPlayerList().getPlayers()) : null, null);

        // ---- locations
        add("x coordinate|x-coordinate|x coordinates|x-coordinates|x position|x-position|x positions|x-positions|x location|x-location|x locations|x-locations", o -> { Loc l = Mc.locOf(o); return l == null ? null : n(l.x()); }, null);
        add("y coordinate|y-coordinate|y coordinates|y-coordinates|y position|y-position|y positions|y-positions|y location|y-location|y locations|y-locations", o -> { Loc l = Mc.locOf(o); return l == null ? null : n(l.y()); }, null);
        add("z coordinate|z-coordinate|z coordinates|z-coordinates|z position|z-position|z positions|z-positions|z location|z-location|z locations|z-locations", o -> { Loc l = Mc.locOf(o); return l == null ? null : n(l.z()); }, null);
        add("altitude|altitudes", o -> {
            Loc l = Mc.locOf(o); if (l == null || l.level() == null) return null;
            BlockPos.MutableBlockPos p = BlockPos.containing(l.x(), l.y(), l.z()).mutable(); double d = 0;
            while (p.getY() > l.level().getMinY() && l.level().getBlockState(p.move(0, -1, 0)).isAir()) d++;
            return n(d + (l.y() - Math.floor(l.y()))); }, null);
        add("middle point|center point|middle|center", o -> { Loc l = Mc.locOf(o); return l == null ? null : new Loc(l.level(), Math.floor(l.x()) + 0.5, Math.floor(l.y()) + 0.5, Math.floor(l.z()) + 0.5, l.yaw(), l.pitch()); }, null);

        // ---- worlds
        add("sea level", o -> o instanceof ServerLevel w ? n(w.getSeaLevel()) : null, null);
        add("difficulty|difficulties", o -> o instanceof ServerLevel w ? w.getDifficulty().getSerializedName() : null, null);
        add("environment|world environment", o -> o instanceof ServerLevel w ? w.dimension().identifier().getPath() : null, null);
        add("lunar phase|moon phase|lunar phases|moon phases", o -> o instanceof ServerLevel w ? (Mc.tryInvoke(w, "getDayTime") instanceof Long t ? n(Math.floorMod(t / 24000L, 8L)) : null) : null, null);
        add("view distance|view distances", o -> o instanceof ServerLevel w && Mc.server != null ? n(Mc.server.getPlayerList().getViewDistance()) : o instanceof ServerPlayer p ? n(p.requestedViewDistance()) : null, null);

        // ---- blocks
        add("redstone power", o -> o instanceof Blk b ? n(b.level().getBestNeighborSignal(b.pos())) : null, null);
        add("temperature|temperatures", o -> o instanceof Blk b ? n(b.level().getBiome(b.pos()).value().getBaseTemperature()) : null, null);
        add("beacon tier", o -> o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity be ? field(be, "levels") instanceof Integer i ? n(i) : null : null, null);
        add("primary beacon effect|primary effect", o -> o instanceof Blk b ? beaconEffect(b, "primaryPower") : null, null);
        add("secondary beacon effect|secondary effect", o -> o instanceof Blk b ? beaconEffect(b, "secondaryPower") : null, null);
        add("command block command|command", o -> o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.CommandBlockEntity be ? be.getCommandBlock().getCommand() : null,
                (o, v) -> { if (o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.CommandBlockEntity be) { be.getCommandBlock().setCommand(Types.str(v)); be.setChanged(); } });
        add("exact item|exact items", o -> o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.DecoratedPotBlockEntity be ? be.getTheItem() : null, null);
        add("ringing time", o -> o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BellBlockEntity be ? new Types.Timespan(be.ticks) : null, null);
        add("max honey level|maximum honey level|max honey levels|maximum honey levels", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LEVEL_HONEY) ? n(5) : null, null);

        // ---- items
        add("item amount|itemstack amount|item size|itemstack size|item number|itemstack number", o -> o instanceof ItemStack s ? n(s.getCount()) : null,
                (o, v) -> { if (o instanceof ItemStack s && v != null) s.setCount((int) Math.max(0, num(v))); });
        add("maximum stack size|max stack size|maximum stacksize|max stacksize|maximum stack|max stack", o -> o instanceof ItemStack s ? n(s.getMaxStackSize()) : null, null);
        add("maximum durability|max durability|maximum damage|max damage|maximum durabilities", o -> o instanceof ItemStack s ? n(s.getMaxDamage()) : null, null);
        add("damage|damages|damage value|damage values|durability|durabilities", o -> o instanceof ItemStack s ? n(s.getDamageValue()) : null,
                (o, v) -> { if (o instanceof ItemStack s && v != null) s.setDamageValue((int) Math.max(0, num(v))); });
        add("block hardness|hardness", o -> o instanceof ItemStack s && s.getItem() instanceof net.minecraft.world.item.BlockItem bi ? n(bi.getBlock().defaultBlockState().getDestroySpeed(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) : null, null);
        add("maximum item use time|max item use time|maximum item usage time|max item usage time|maximum use time|max use time|maximum use duration", o -> o instanceof ItemStack s ? new Types.Timespan(s.getUseDuration(null)) : null, null);
    }
}
