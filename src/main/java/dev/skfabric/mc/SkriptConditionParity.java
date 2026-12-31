package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldgenRandom;

import java.util.List;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;

/** Skript boolean conditions on entities, blocks, items, dates and hands. Negation ("isn't") is handled by the parser. */
public final class SkriptConditionParity {
    private SkriptConditionParity() {}

    private static void entity(String suffix, Predicate<Entity> f) {
        cond("%entities% (is|are) " + suffix, (c, a) -> { List<Entity> l = Mc.entities(a[0], c); return !l.isEmpty() && l.stream().allMatch(f); });
    }
    private static void block(String suffix, Predicate<Blk> f) {
        cond("%blocks% (is|are) " + suffix, (c, a) -> { List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof Blk b && f.test(b))) return false; return true; });
    }
    private static void item(String suffix, Predicate<ItemStack> f) {
        cond("%itemtypes% (is|are) " + suffix, (c, a) -> { List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) { ItemStack s = Mc.stackOf(o); if (s == null || !f.test(s)) return false; } return true; });
    }
    private static BlockState st(Blk b) { return b.level().getBlockState(b.pos()); }

    public static void register() {
        // ---- entities
        entity("(:left|right)( |-)handed", e -> e instanceof Mob m ? m.getMainArm() == HumanoidArm.LEFT : e instanceof Player p && p.getMainArm() == HumanoidArm.LEFT);
        entity("invulnerable|invincible", Entity::isInvulnerable);
        entity("invisible", Entity::isInvisible);
        entity("visible", e -> !e.isInvisible());
        entity("sheared|shorn", e -> e instanceof Sheep s && s.isSheared());
        entity("[properly] saddled", e -> e instanceof LivingEntity l && !l.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.SADDLE).isEmpty());
        cond("%livingentities% (isn't|is not|aren't|are not) [:properly] saddled", (c, a) -> { List<Entity> l = Mc.entities(a[0], c); return !l.isEmpty() && l.stream().allMatch(e -> !(e instanceof LivingEntity le) || le.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.SADDLE).isEmpty()); });
        entity("charging [a[n]] fireball", e -> e instanceof Ghast g && g.isCharging());
        entity("climbing", e -> e instanceof LivingEntity l && l.onClimbable());
        entity("dancing", e -> e instanceof Parrot p && p.isPartyParrot());
        entity("eating", e -> e instanceof Panda p ? p.isEating() : e instanceof Fox f && f.isFaceplanted());
        entity("frozen", Entity::isFullyFrozen);
        entity("riptiding", e -> e instanceof LivingEntity l && l.isAutoSpinAttack());
        entity("rolling", e -> e instanceof Panda p && p.isRolling());
        entity("sneezing", e -> e instanceof Panda p && p.isSneezing());
        entity("on (its|their) back[s]", e -> e instanceof Panda p && p.isOnBack());
        entity("screaming", e -> e instanceof Goat g && g.isScreamingGoat());
        entity("tameable", e -> e instanceof TamableAnimal || e instanceof AbstractHorse);
        entity("wet", Entity::isInWaterOrRain);
        entity("persistent", e -> e instanceof Mob m && m.isPersistenceRequired());
        entity("despawn (on chunk unload|when far away)", e -> e instanceof Mob m && !m.isPersistenceRequired());
        entity("[a[n]] slime chunk|slime chunks|slimey", e -> e.level() instanceof ServerLevel w && isSlimeChunk(w, e.blockPosition().getX() >> 4, e.blockPosition().getZ() >> 4));

        // ---- blocks
        block("flammable", b -> st(b).ignitedByLava());
        block("occluding", b -> st(b).canOcclude());
        block("transparent", b -> !st(b).canOcclude());
        block("passable", b -> st(b).getCollisionShape(b.level(), b.pos()).isEmpty());
        block("solid", b -> st(b).isSolid());
        block("[a[n]] slime chunk|slime chunks|slimey", b -> isSlimeChunk(b.level(), b.pos().getX() >> 4, b.pos().getZ() >> 4));
        cond("%blocks%'[s] lid[s] (is|are) (open[ed])", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof Blk b && openLid(b))) return false; return !l.isEmpty(); });
        cond("%blocks%'[s] lid[s] (is|are) close[d]", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof Blk b && !openLid(b))) return false; return !l.isEmpty(); });

        // ---- items
        item("stackable", s -> s.getMaxStackSize() > 1);
        item("unbreakable", s -> s.has(DataComponents.UNBREAKABLE));
        item("breakable", s -> !s.has(DataComponents.UNBREAKABLE));
        item("[furnace] fuel", s -> s.has(DataComponents.COOKING_FUEL));
        item("interactable", SkriptConditionParity::interactable);
        cond("%chunk% (is|are) ([a[n]] slime chunk|slime chunks|slimey)", (c, a) -> { List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof SkBeeRemainingMinecraft.ChunkRef r && isSlimeChunk(r.level(), r.cx(), r.cz()))) return false; return true; });
        cond("%chunk% (isn't|is not|aren't|are not) ([a[n]] slime chunk|slime chunks|slimey)", (c, a) -> { List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof SkBeeRemainingMinecraft.ChunkRef r) || isSlimeChunk(r.level(), r.cx(), r.cz())) return false; return true; });
        cond("%itemtypes% (isn't|is not|aren't|are not) interactable", (c, a) -> { List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) { ItemStack s = Mc.stackOf(o); if (s == null || interactable(s)) return false; } return true; });

        // ---- hands
        cond("[%livingentities%] ha(s|ve) %itemtypes% in [main] hand", (c, a) -> held(a, c, InteractionHand.MAIN_HAND));
        cond("[%livingentities%] ha(s|ve) %itemtypes% in off[(-| )]hand", (c, a) -> held(a, c, InteractionHand.OFF_HAND));
        cond("off[ |-]hand[s] of %livingentities% (is|are) raised", (c, a) -> raised(a[0], c));
        cond("%livingentities%'[s] off[ |-]hand[s] (is|are) raised", (c, a) -> raised(a[0], c));

        // ---- dates
        cond("%dates% ha(s|ve) passed", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof Types.Date d && d.millis() < System.currentTimeMillis())) return false; return !l.isEmpty(); });
    }

    private static boolean held(Expr[] a, Ctx c, InteractionHand hand) {
        List<Object> who = a[0] == null ? List.of() : a[0].all(c);
        if (a[0] == null) { Object p = c.get("player"); if (p == null) p = c.get("sender"); if (p != null) who = List.of(p); }
        if (who.isEmpty()) return false;
        for (Object o : who) {
            if (!(o instanceof LivingEntity l)) return false;
            ItemStack in = l.getItemInHand(hand);
            boolean any = false;
            for (Object want : a[1].all(c)) { ItemStack w = Mc.stackOf(want); if (w != null && !in.isEmpty() && in.getItem() == w.getItem()) any = true; }
            if (!any) return false;
        }
        return true;
    }
    private static boolean raised(Expr e, Ctx c) {
        List<Entity> l = Mc.entities(e, c);
        return !l.isEmpty() && l.stream().allMatch(x -> x instanceof LivingEntity le && le.isUsingItem() && le.getUsedItemHand() == InteractionHand.OFF_HAND);
    }
    private static boolean openLid(Blk b) {
        var s = st(b);
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) return s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN);
        return b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity ch && ch.getOpenNess(1f) > 0f;
    }
    /** True when a block item's block overrides right-click use, or the block has a block entity to open. */
    private static boolean interactable(ItemStack s) {
        if (!(s.getItem() instanceof net.minecraft.world.item.BlockItem bi)) return false;
        var b = bi.getBlock();
        try {
            var m = b.getClass().getMethod("useWithoutItem", net.minecraft.world.level.Level.class, Player.class, net.minecraft.world.phys.BlockHitResult.class);
            if (m.getDeclaringClass() != net.minecraft.world.level.block.Block.class && m.getDeclaringClass() != net.minecraft.world.level.block.state.BlockBehaviour.class) return true;
        } catch (NoSuchMethodException ignored) { }
        return b instanceof net.minecraft.world.level.block.EntityBlock;
    }
    static boolean isSlimeChunk(ServerLevel w, int cx, int cz) {
        return WorldgenRandom.seedSlimeChunk(cx, cz, w.getSeed(), 987234911L).nextInt(10) == 0;
    }
}
