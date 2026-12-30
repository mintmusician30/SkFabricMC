package dev.skfabric.mc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Item model data, panda genes, death location and play time, humidity, block data, facing, coordinates, dyeing, server transfer. */
public final class SkriptPlayerWorldParity {
    private SkriptPlayerWorldParity() {}

    private static Object field(Object o, String n) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
        return null;
    }
    private static ServerPlayer online(Object o) {
        if (o instanceof ServerPlayer p) return p;
        if (o instanceof McTypes.Off f && Mc.server != null) return Mc.server.getPlayerList().getPlayer(f.id());
        return null;
    }
    private static UUID idOf(Object o) { return o instanceof ServerPlayer p ? p.getUUID() : o instanceof McTypes.Off f ? f.id() : null; }

    public static void register() {
        add("custom model data|model data", o -> { if (!(o instanceof ItemStack s)) return null; CustomModelData d = s.get(DataComponents.CUSTOM_MODEL_DATA); return d == null || d.floats().isEmpty() ? null : (Object) (double) d.floats().get(0); },
                (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.CUSTOM_MODEL_DATA); else s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) Types.toNum(v)), List.of(), List.of(), List.of())); } });
        add("main gene|main genes", o -> o instanceof Panda p ? p.getMainGene().getSerializedName() : null, null);
        add("hidden gene|hidden genes", o -> o instanceof Panda p ? p.getHiddenGene().getSerializedName() : null, null);

        add("last death location|last death locations|death location|death locations", o -> {
            ServerPlayer p = online(o); if (p == null || Mc.server == null) return null; var gp = p.getLastDeathLocation().orElse(null); if (gp == null) return null;
            ServerLevel w = Mc.server.getLevel(gp.dimension()); return w == null ? null : new Loc(w, gp.pos().getX() + 0.5, gp.pos().getY(), gp.pos().getZ() + 0.5, 0f, 0f); }, null);
        add("time played|play time|playtime", o -> {
            ServerPlayer p = online(o);
            if (p != null) return new Types.Timespan(p.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)));
            UUID id = idOf(o); if (id == null || Mc.server == null) return null;
            Path f = Mc.server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(id + ".json");
            try { if (!Files.exists(f)) return null; JsonObject st = JsonParser.parseString(Files.readString(f)).getAsJsonObject().getAsJsonObject("stats");
                return st == null || !st.has("minecraft:custom") || !st.getAsJsonObject("minecraft:custom").has("minecraft:play_time") ? new Types.Timespan(0) : new Types.Timespan(st.getAsJsonObject("minecraft:custom").get("minecraft:play_time").getAsLong());
            } catch (Exception e) { return null; } }, null);

        add("humidity|humidities", o -> { if (!(o instanceof Blk b)) return null; Object cs = field(b.level().getBiome(b.pos()).value(), "climateSettings");
            return cs != null && Mc.tryInvoke(cs, "downfall") instanceof Float f ? (Object) (double) f : null; }, null);
        add("debug info|debug information", o -> o == null ? null : o.getClass().getSimpleName() + ": " + Types.str(o), null);
        add("block data|blockdata", o -> o instanceof Blk b ? b.level().getBlockState(b.pos()) : o instanceof net.minecraft.world.entity.Display.BlockDisplay d ? Mc.tryInvoke(d, "getBlockState") : o instanceof net.minecraft.world.entity.item.FallingBlockEntity f ? f.getBlockState() : null,
                (o, v) -> { if (o instanceof Blk b) { BlockState st = v instanceof BlockState bs ? bs : (v instanceof String s ? McTypes.parseBlockState(s) : null); if (st == null) throw new SkriptException("'" + Types.str(v) + "' is not a block data"); b.level().setBlock(b.pos(), st, 3); } });
        add("horizontal facing|facing", o -> {
            if (o instanceof Entity e) return e.getDirection().getName();
            if (o instanceof Blk b) { BlockState s = b.level().getBlockState(b.pos()); if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return s.getValue(BlockStateProperties.HORIZONTAL_FACING).getName(); if (s.hasProperty(BlockStateProperties.FACING)) return s.getValue(BlockStateProperties.FACING).getName(); }
            return null; }, null);

        expr("[the] (location|position) at [(][x[ ][=[ ]]]%number%, [y[ ][=[ ]]]%number%, [and] [z[ ][=[ ]]]%number%[)][ in %-world%]", a -> Expr.fn(c -> {
            ServerLevel w = a[3] != null ? McEffects.world(a[3], c) : c.get("world") instanceof ServerLevel cw ? cw : Mc.server == null ? null : Mc.server.overworld();
            if (w == null || a.length < 3 || a[0] == null || a[1] == null || a[2] == null) return null; return new Loc(w, Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c)), 0f, 0f); }));

        effect("(dye|color|colour|paint) %itemtypes% (%number%, %number%, %number%)", (c, a) -> {
            int rgb = ((int) Types.toNum(a[1].one(c)) & 255) << 16 | ((int) Types.toNum(a[2].one(c)) & 255) << 8 | ((int) Types.toNum(a[3].one(c)) & 255);
            for (Object o : a[0].all(c)) { ItemStack s = Mc.stackOf(o); if (s != null) s.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb)); } });
        effect("send %players% to [proxy|bungeecord] server %string%", (c, a) -> {
            String t = Types.str(a[1].one(c)).trim(); String host = t; int port = 25565; int i = t.lastIndexOf(':');
            if (i > 0) { try { port = Integer.parseInt(t.substring(i + 1)); host = t.substring(0, i); } catch (NumberFormatException e) { host = t; } }
            for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundTransferPacket(host, port)); });

        cond("%blocks% (is|are) [:un]conditional", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(BlockStateProperties.CONDITIONAL) && b.level().getBlockState(b.pos()).getValue(BlockStateProperties.CONDITIONAL))) return false; return !l.isEmpty(); });
        cond("%objects% (is|are) infinite", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof MobEffectInstance i && i.isInfiniteDuration())) return false; return !l.isEmpty(); });
        cond("%objects% (is|are) ambient", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof MobEffectInstance i && i.isAmbient())) return false; return !l.isEmpty(); });
    }
}
