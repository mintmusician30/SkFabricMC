package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;

public final class McConds {
    private McConds() {}

    private static void player(String suffix, Predicate<ServerPlayer> f) {
        cond("%players% (is|are) " + suffix, (c, a) -> { var l = Mc.players(a[0], c); return !l.isEmpty() && l.stream().allMatch(f); });
    }
    private static void entity(String suffix, Predicate<Entity> f) {
        cond("%entities% (is|are) " + suffix, (c, a) -> { var l = Mc.entities(a[0], c); return !l.isEmpty() && l.stream().allMatch(f); });
    }
    private static void block(String suffix, Predicate<Blk> f) {
        cond("%blocks% (is|are) " + suffix, (c, a) -> { for (Object o : a[0].all(c)) if (!(o instanceof Blk b && f.test(b))) return false; return !a[0].all(c).isEmpty(); });
    }

    public static void register() {
        // ---- type checks: so `x is a/an <type>` works (not only numbers/texts); both articles accepted
        cond("%objects% (is|are) (a|an) world", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof ServerLevel)) return false; return true; });
        cond("%objects% (is|are) (a|an) block", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof Blk)) return false; return true; });
        cond("%objects% (is|are) (a|an) location", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof Loc)) return false; return true; });
        cond("%objects% (is|are) (a|an) item", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof ItemStack)) return false; return true; });
        cond("%objects% (is|are) (a|an) itemstack", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof ItemStack)) return false; return true; });
        cond("%objects% (is|are) (a|an) entity type", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof EntityType)) return false; return true; });
        cond("%objects% (is|are) (a|an) gamemode", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof GameType)) return false; return true; });
        cond("%objects% (is|are) (a|an) console", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (o != Mc.CONSOLE) return false; return true; });
        cond("%objects% (is|are) (a|an) player", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof ServerPlayer)) return false; return true; });
        cond("%objects% (is|are) player", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof ServerPlayer)) return false; return true; });
        cond("%objects% (is|are) (a|an) living entity", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof LivingEntity)) return false; return true; });
        cond("%objects% (is|are) (a|an) entity", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof Entity)) return false; return true; });
        cond("%objects% (is|are) (a|an) offline player", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!(o instanceof ServerPlayer) && !(o instanceof McTypes.Off)) return false; return true; });
        // ---- player permissions & state
        cond("%player% has permission %string%", (c, a) -> { var l = Mc.players(a[0], c); return !l.isEmpty() && l.stream().allMatch(p -> Mc.hasPerm(p, Mc.str(a[1], c))); });
        player("op", Mc::isOp);
        cond("%objects% (is|are) online", (c, a) -> { var l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (Mc.players(Expr.constant(o), c).isEmpty()) return false; return true; });
        player("sneaking", ServerPlayer::isShiftKeyDown);
        player("sprinting", ServerPlayer::isSprinting);
        player("flying", p -> p.getAbilities().flying);
        cond("%player% can fly", (c, a) -> { var l = Mc.players(a[0], c); return !l.isEmpty() && l.stream().allMatch(p -> p.getAbilities().mayfly); });
        player("sleeping", ServerPlayer::isSleeping);
        player("blocking", ServerPlayer::isBlocking);
        player("gliding", ServerPlayer::isFallFlying);
        player("swimming", ServerPlayer::isSwimming);
        player("on ground", Entity::onGround);
        player("in water", Entity::isInWater);
        player("in lava", Entity::isInLava);
        player("burning", Entity::isOnFire);
        player("dead", p -> !p.isAlive() || p.isDeadOrDying());
        player("alive", p -> p.isAlive() && !p.isDeadOrDying());
        cond("%player% has cooldown on %itemtype%", (c, a) -> { ItemStack s = Mc.stackOf(a[1].one(c)); return Mc.players(a[0], c).stream().anyMatch(p -> p.getCooldowns().isOnCooldown(s)); });
        cond("%player%'s gamemode is %gamemode%", (c, a) -> { GameType g = (GameType) a[1].one(c); return Mc.players(a[0], c).stream().anyMatch(p -> p.gameMode.getGameModeForPlayer() == g); });

        cond("%entities% (is|are) in %world%", (c, a) -> { Object w = a[1].one(c); var l = Mc.entities(a[0], c); return !l.isEmpty() && l.stream().allMatch(e -> Mc.lvl(e) == w); });

        // ---- inventory & items
        cond("%objects% has enough space for %itemstack%", (c, a) -> {
            ItemStack s = Mc.stackOf(a[1].one(c));
            for (Container inv : McEffects.containers(a[0], c)) { if (spaceFor(inv, s) < s.getCount()) return false; }
            return !McEffects.containers(a[0], c).isEmpty();
        });
        cond("%objects% has %itemstack%", (c, a) -> {
            for (Container inv : McEffects.containers(a[0], c)) {
                for (Object want : a[1].all(c)) { ItemStack w = Mc.stackOf(want); if (countOf(inv, w.getItem()) < w.getCount()) return false; }
                return true;
            }
            return false;
        });
        cond("%itemstack% is enchanted with %enchantment%", (c, a) -> {
            @SuppressWarnings("unchecked") Holder<net.minecraft.world.item.enchantment.Enchantment> e = (Holder<net.minecraft.world.item.enchantment.Enchantment>) a[1].one(c);
            return a[0].one(c) instanceof ItemStack s && EnchantmentHelper.getItemEnchantmentLevel(e, s) > 0;
        });
        cond("custom potion %string% exists", (c, a) -> McEffects.POTION_PRESETS.containsKey(McEffects.potionKey(Mc.str(a[0], c))));
        cond("%itemstack% is custom item %string%", (c, a) -> {
            Object value = a[0].one(c);
            return value instanceof ItemStack stack && Objects.equals(Mc.customItemId(stack), Mc.str(a[1], c).trim().toLowerCase(Locale.ROOT).replace(' ', '_'));
        });
        cond("custom item %string% exists", (c, a) -> Mc.hasCustomItem(Mc.str(a[0], c)));
        cond("custom recipe %string% exists", (c, a) -> McEffects.SCRIPT_RECIPES.containsKey(McEffects.recipeKey(Mc.str(a[0], c))));
        cond("%itemstack% is enchanted", (c, a) -> a[0].one(c) instanceof ItemStack s && s.isEnchanted());
        cond("%itemstack% is unbreakable", (c, a) -> a[0].one(c) instanceof ItemStack s && s.has(DataComponents.UNBREAKABLE));
        cond("%itemstack% is air", (c, a) -> { Object o = a[0].one(c); return o == null || Mc.itemOf(o) == Items.AIR || (o instanceof ItemStack s && s.isEmpty()); });
        cond("%itemstack% is edible", (c, a) -> a[0].one(c) instanceof ItemStack s && s.has(DataComponents.FOOD));
        cond("%itemstack% is [a ]block", (c, a) -> Mc.itemOf(a[0].one(c)) instanceof BlockItem);
        cond("%itemstack% is similar to %itemstack%", (c, a) -> Mc.itemOf(a[0].one(c)) == Mc.itemOf(a[1].one(c)));

        // ---- entities
        entity("alive", Entity::isAlive);
        entity("on fire", Entity::isOnFire);
        entity("glowing", Entity::isCurrentlyGlowing);
        entity("invisible", Entity::isInvisible);
        entity("silent", Entity::isSilent);
        entity("baby", e -> e instanceof LivingEntity l && l.isBaby());
        entity("tamed", e -> e instanceof TamableAnimal t && t.isTame());
        entity("leashed", e -> e instanceof Leashable l && l.isLeashed());
        cond("%livingentity% has potion effect %statuseffect%", (c, a) -> {
            @SuppressWarnings("unchecked") Holder<MobEffect> m = (Holder<MobEffect>) a[1].one(c);
            return Mc.entities(a[0], c).stream().anyMatch(e -> e instanceof LivingEntity l && l.hasEffect(m));
        });
        cond("%livingentity% has potion effect %statuseffect% of tier %number%", (c, a) -> {
            @SuppressWarnings("unchecked") Holder<MobEffect> m = (Holder<MobEffect>) a[1].one(c);
            int tier = Math.max(1, (int) Mc.num(a[2], c, 1));
            return Mc.entities(a[0], c).stream().anyMatch(e -> e instanceof LivingEntity l
                    && l.getEffect(m) != null && l.getEffect(m).getAmplifier() + 1 == tier);
        });
        cond("%livingentity% has at least %timespan% of %statuseffect% remaining", (c, a) -> {
            @SuppressWarnings("unchecked") Holder<MobEffect> m = (Holder<MobEffect>) a[2].one(c);
            long ticks = Mc.ticksOf(a[1].one(c), 0);
            return Mc.entities(a[0], c).stream().anyMatch(e -> e instanceof LivingEntity l
                    && l.getEffect(m) != null && l.getEffect(m).getDuration() >= ticks);
        });

        // ---- blocks & locations
        block("solid", b -> !b.state().getCollisionShape(b.level(), b.pos()).isEmpty());
        block("liquid", b -> !b.state().getFluidState().isEmpty());
        block("passable", b -> b.state().getCollisionShape(b.level(), b.pos()).isEmpty());
        block("powered", b -> b.level().hasNeighborSignal(b.pos()));
        cond("%location% is within %location% and %location%", (c, a) -> {
            Loc p = Mc.needLoc(a[0], c), x = Mc.needLoc(a[1], c), y = Mc.needLoc(a[2], c);
            return p.level() == x.level()
                    && p.x() >= Math.min(x.x(), y.x()) && p.x() <= Math.max(x.x(), y.x())
                    && p.y() >= Math.min(x.y(), y.y()) && p.y() <= Math.max(x.y(), y.y())
                    && p.z() >= Math.min(x.z(), y.z()) && p.z() <= Math.max(x.z(), y.z());
        });
        cond("%entity% is within %location% and %location%", (c, a) -> {
            Object value = a[0].one(c); Loc p = Mc.locOf(value), x = Mc.needLoc(a[1], c), y = Mc.needLoc(a[2], c);
            return p != null && p.level() == x.level()
                    && p.x() >= Math.min(x.x(), y.x()) && p.x() <= Math.max(x.x(), y.x())
                    && p.y() >= Math.min(x.y(), y.y()) && p.y() <= Math.max(x.y(), y.y())
                    && p.z() >= Math.min(x.z(), y.z()) && p.z() <= Math.max(x.z(), y.z());
        });
        cond("%entity% is within %number% blocks of %location%", (c, a) -> {
            Loc p = Mc.locOf(a[0].one(c)), centre = Mc.needLoc(a[2], c);
            double radius = Math.max(0, Mc.num(a[1], c, 0));
            return p != null && p.level() == centre.level() && p.vec().distanceToSqr(centre.vec()) <= radius * radius;
        });
        cond("chunk at %location% is loaded", (c, a) -> { Loc l = Mc.needLoc(a[0], c); return l.level().hasChunkAt(l.pos()); });
        // "%block% is stone" - must come after the property-style block conditions above
        cond("%blocks% is %itemtype%", (c, a) -> {
            Object o = a[0].one(c);
            if (o instanceof Blk || o instanceof ItemStack || o instanceof Item) return Mc.itemMatches(o, a[1].all(c));
            // not a block or item (a number, text, variable ...): this pattern also swallows plain `x is y`, so compare the values instead
            List<Object> rs = a[1].all(c);
            if (o == null) return rs.isEmpty();
            for (Object r : rs) if (dev.skfabric.engine.Types.equal(o, r)) return true;
            return false;
        });
    }

    static int countOf(Container inv, Item it) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) { ItemStack s = inv.getItem(i); if (s.getItem() == it) n += s.getCount(); }
        return n;
    }
    static int spaceFor(Container inv, ItemStack want) {
        int space = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) space += want.getMaxStackSize();
            else if (s.getItem() == want.getItem()) space += Math.max(0, s.getMaxStackSize() - s.getCount());
        }
        return space;
    }
}
