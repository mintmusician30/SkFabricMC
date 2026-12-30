package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.border.WorldBorder;

import java.util.*;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Gap-list syntax, part 1: age, enchantment glint, item model, world border sizing, poison/cure and pressed input keys. */
public final class GapListSyntaxPart1 {
    private GapListSyntaxPart1() {}

    private static void age(Expr e, Ctx c, boolean baby) {
        for (LivingEntity l : Mc.of(e, c, LivingEntity.class)) if (l instanceof AgeableMob m) m.setBaby(baby);
    }
    private static void glint(Expr e, Ctx c, Boolean v) {
        for (Object o : e.all(c)) { ItemStack s = Mc.liveStack(o, "Changing the glint"); if (v == null) s.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE); else s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, v); }
    }
    private static boolean pressing(ServerPlayer p, String key) {
        Input in = p.getLastClientInput();
        return switch (key.toLowerCase(Locale.ROOT).trim()) {
            case "forward", "forwards", "w" -> in.forward();
            case "backward", "backwards", "back", "s" -> in.backward();
            case "left", "a" -> in.left();
            case "right", "d" -> in.right();
            case "jump", "space" -> in.jump();
            case "sneak", "shift", "sneaking" -> in.shift();
            case "sprint", "sprinting" -> in.sprint();
            default -> throw new SkriptException("Unknown input key '" + key + "' (forward, backward, left, right, jump, sneak, sprint)");
        };
    }

    public static void register() {
        // ---- age
        effect("make %livingentities% [a[n]] adult", (c, a) -> age(a[0], c, false));
        effect("make %livingentities% [a[n]] (baby|child)", (c, a) -> age(a[0], c, true));
        effect("force %livingentities% to be[come] a[n] adult", (c, a) -> age(a[0], c, false));
        effect("force %livingentities% to be[come] a[n] (baby|child)", (c, a) -> age(a[0], c, true));

        // ---- enchantment glint override
        effect("(force|make) %itemtypes% [to] [start] glint[ing]", (c, a) -> glint(a[0], c, true));
        effect("(force|make) %itemtypes% [to] (not|stop) glint[ing]", (c, a) -> glint(a[0], c, false));
        effect("(clear|delete|reset) %itemtypes%'[s] enchantment glint override", (c, a) -> glint(a[0], c, null));
        effect("(clear|delete|reset) [the] enchantment glint override of %itemtypes%", (c, a) -> glint(a[0], c, null));
        cond("%itemtypes% (is|are) forced to glint", (c, a) -> { for (Object o : a[0].all(c)) if (!(o instanceof ItemStack s && Boolean.TRUE.equals(s.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)))) return false; return !a[0].all(c).isEmpty(); });
        cond("%itemtypes% (is|are) forced to not glint", (c, a) -> { for (Object o : a[0].all(c)) if (!(o instanceof ItemStack s && Boolean.FALSE.equals(s.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)))) return false; return !a[0].all(c).isEmpty(); });
        expr("%itemtype% with [the] [item] model %string%", a -> Expr.fn(c -> {
            ItemStack s = Mc.stackOf(a[0].one(c)).copy();
            net.minecraft.resources.Identifier id = net.minecraft.resources.Identifier.tryParse(Mc.str(a[1], c));
            if (id == null) throw new SkriptException("Invalid item model id: " + Mc.str(a[1], c));
            s.set(DataComponents.ITEM_MODEL, id);
            return s;
        }));

        // ---- world border sizing (diameter blocks; radius counts double)
        expr("[the] world[ ]border of %worlds/players%", a -> c -> { List<Object> o = new ArrayList<>(); for (Object w : a[0].all(c)) { if (w instanceof ServerLevel l) o.add(l.getWorldBorder()); else if (w instanceof ServerPlayer p) { WorldBorder b = EntityItemWorldGapSyntax.border(p); if (b != null) o.add(b); } } return o; });
        for (String verb : new String[]{"(expand|grow)", "(contract|shrink)"}) for (String unit : new String[]{"diameter", "radius"}) for (String mode : new String[]{"by", "to"}) {
            final boolean grow = verb.startsWith("(expand"), rad = unit.equals("radius"), by = mode.equals("by");
            effect(verb + " [the] " + unit + " of %worldborders% " + mode + " %number%", (c, a) -> border(a, c, grow, rad, by));
            effect(verb + " %worldborders%'[s] " + unit + " " + mode + " %number%", (c, a) -> border(a, c, grow, rad, by));
            if (!rad) effect(verb + " %worldborders% " + mode + " %number%", (c, a) -> border(a, c, grow, false, by));
        }

        // ---- poison / cure
        effect("poison %livingentities%[ for %timespan%]", (c, a) -> {
            int ticks = a[1] == null ? 100 : (int) Types.toNum(a[1].one(c));
            for (LivingEntity l : Mc.of(a[0], c, LivingEntity.class)) l.addEffect(new MobEffectInstance(MobEffects.POISON, ticks));
        });
        effect("(cure|unpoison) %livingentities%[ (from|of) poison]", (c, a) -> { for (LivingEntity l : Mc.of(a[0], c, LivingEntity.class)) l.removeEffect(MobEffects.POISON); });

        // ---- pressed input keys (state as of the last input packet)
        cond("%players% (is|are) pressing %objects%", (c, a) -> { var ps = Mc.players(a[0], c); for (Object k : a[1].all(c)) for (ServerPlayer p : ps) if (!pressing(p, Types.str(k))) return false; return !ps.isEmpty(); });
        cond("%players% (isn't|is not|aren't|are not) pressing %objects%", (c, a) -> { var ps = Mc.players(a[0], c); for (Object k : a[1].all(c)) for (ServerPlayer p : ps) if (pressing(p, Types.str(k))) return false; return !ps.isEmpty(); });
    }

    private static void border(Expr[] a, Ctx c, boolean grow, boolean radius, boolean by) {
        double n = Types.toNum(a[1].one(c)) * (radius ? 2 : 1);
        for (Object o : a[0].all(c)) if (o instanceof WorldBorder b) {
            double size = by ? b.getSize() + (grow ? n : -n) : n;
            b.setSize(Math.max(1, size));
        }
    }
}
