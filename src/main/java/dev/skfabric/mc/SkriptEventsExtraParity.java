package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.event;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Interaction, tracking and reload events plus a few effects, conditions and block/entity expressions. */
public final class SkriptEventsExtraParity {
    private SkriptEventsExtraParity() {}

    private static boolean cancelled(String ev, java.util.function.Consumer<Ctx> fill) { return Bus.has(ev) && Bus.fire(ev, fill).cancelled; }

    public static void register() {
        event("player interact", "player interact", null);
        event("player interact at entity", "player interact (at|on) entity", null);
        event("player shear entity", "player shear entity", null);
        event("player track entity", "player track entity", null);
        event("player untrack entity", "player untrack entity", null);
        event("server resources reload", "server resources reload[ed]", null);
        event("chat", "async [player] chat", null);

        effect("(cancel|interrupt) [the] us[ag]e of %livingentities%'[s] [active|current] item", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l) l.stopUsingItem(); });
        effect("un(leash|lead) [holder of] %entities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof Mob m) m.dropLeash(); });
        effect("un[-]shear %livingentities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof Sheep s) s.setSheared(false); });

        cond("[the] event is cancel[l]ed", (c, a) -> c.cancelled);
        cond("%players% (is|are) (chat|text) filtering (on|enabled)", (c, a) -> { List<Entity> l = Mc.entities(a[0], c); return !l.isEmpty() && l.stream().allMatch(e -> e instanceof ServerPlayer p && p.isTextFilteringEnabled()); });
        cond("%players% (is|are) see chat colo[u]r[s|ing]", (c, a) -> { List<Entity> l = Mc.entities(a[0], c); return !l.isEmpty() && l.stream().allMatch(e -> e instanceof ServerPlayer p && p.clientInformation().chatColors()); });

        // ---- blocks
        add("dust stage|dusted stage|dust value|dusting value|dust progress|dust progression|brush stage|brushing stage|brush value|brushing value|brush progress|brushing progress|brush progression|brushing progression",
                o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(BlockStateProperties.DUSTED) ? (Object) (double) b.level().getBlockState(b.pos()).getValue(BlockStateProperties.DUSTED) : null,
                (o, v) -> { if (o instanceof Blk b && v != null && b.level().getBlockState(b.pos()).hasProperty(BlockStateProperties.DUSTED))
                    b.level().setBlock(b.pos(), b.level().getBlockState(b.pos()).setValue(BlockStateProperties.DUSTED, (int) Math.max(0, Math.min(3, Types.toNum(v)))), 3); });
        add("max dust stage|maximum dust stage|max dust value|maximum dust value|max brush stage|maximum brush stage", o -> o instanceof Blk b && b.level().getBlockState(b.pos()).hasProperty(BlockStateProperties.DUSTED) ? (Object) 3.0 : null, null);
        add("brushable item|buried item", o -> o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof BrushableBlockEntity be ? be.getItem() : null, null);

        // ---- misc expressions
        expr("entit(y|ies) from %strings%", a -> c -> { List<Object> out = new ArrayList<>(); if (Mc.server == null) return out;
            for (Object o : a[0].all(c)) { UUID id; try { id = o instanceof UUID u ? u : UUID.fromString(Types.str(o).trim()); } catch (IllegalArgumentException e) { continue; }
                for (ServerLevel w : Mc.server.getAllLevels()) { Entity e = w.getEntity(id); if (e != null) { out.add(e); break; } } }
            return out; });
        expr("[all [[of] the]|the] [server] operators", a -> c -> { List<Object> out = new ArrayList<>(); if (Mc.server != null) for (String n : Mc.server.getPlayerList().getOps().getUserList()) out.add(n); return out; });
    }

    public static void registerHooks() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl) || hand != InteractionHand.MAIN_HAND || !Bus.has("player interact")) return InteractionResult.PASS;
            boolean cancel = cancelled("player interact", c -> c.set("player", p).set("block", new Blk(sl, hit.getBlockPos())).set("item", p.getMainHandItem()).set("world", sl).set("click-action", "right click block"));
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND || !Bus.has("player interact")) return InteractionResult.PASS;
            boolean cancel = cancelled("player interact", c -> c.set("player", p).set("item", p.getMainHandItem()).set("world", Mc.lvl(p)).set("click-action", "right click air"));
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            boolean cancel = cancelled("player interact", c -> c.set("player", p).set("entity", entity).set("item", p.getMainHandItem()).set("world", Mc.lvl(p)).set("click-action", "right click entity"));
            cancel |= cancelled("player interact at entity", c -> c.set("player", p).set("entity", entity).set("item", p.getMainHandItem()).set("world", Mc.lvl(p)));
            if (p.getMainHandItem().is(Items.SHEARS) && entity instanceof Shearable s && s.readyForShearing())
                cancel |= cancelled("player shear entity", c -> c.set("player", p).set("entity", entity).set("item", p.getMainHandItem()).set("world", Mc.lvl(p)));
            return cancel ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        EntityTrackingEvents.START_TRACKING.register((tracked, player) -> { if (Bus.has("player track entity")) Bus.fire("player track entity", c -> c.set("player", player).set("entity", tracked).set("world", Mc.lvl(player))); });
        EntityTrackingEvents.STOP_TRACKING.register((tracked, player) -> { if (Bus.has("player untrack entity")) Bus.fire("player untrack entity", c -> c.set("player", player).set("entity", tracked).set("world", Mc.lvl(player))); });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> { if (Bus.has("server resources reload")) Bus.fire("server resources reload", c -> {}); });
    }
}
