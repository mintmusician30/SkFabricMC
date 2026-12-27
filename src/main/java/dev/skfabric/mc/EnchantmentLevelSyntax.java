package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.util.*;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;

/** An enchantment together with a level (what Skript calls an "enchantment type"), plus accessors and the "is enchanted" condition. Compiled against 26.3; not run in game. */
public final class EnchantmentLevelSyntax {
    private EnchantmentLevelSyntax() {}

    public record EnchLevel(Holder<Enchantment> enchantment, int level) {
        @Override public String toString() { return enchantment.unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown") + " " + level; }
    }

    private static Holder<Enchantment> ench(Object o) {
        if (o instanceof EnchLevel e) return e.enchantment();
        @SuppressWarnings("unchecked") Holder<Enchantment> h = o instanceof Holder<?> x && x.value() instanceof Enchantment ? (Holder<Enchantment>) x : null;
        return h;
    }
    private static ItemEnchantments of(Object o) {
        ItemStack s; try { s = o instanceof ItemStack i ? i : Mc.stackOf(o); } catch (RuntimeException e) { return null; }
        if (s == null || s.isEmpty()) return null;
        ItemEnchantments e = s.get(DataComponents.ENCHANTMENTS);
        if (e != null && !e.isEmpty()) return e;
        ItemEnchantments stored = s.get(DataComponents.STORED_ENCHANTMENTS);
        return stored != null ? stored : e;
    }
    private static boolean enchanted(Object o, List<Object> with) {
        ItemEnchantments e = of(o); if (e == null || e.isEmpty()) return false;
        if (with.isEmpty()) return true;
        for (Object w : with) { Holder<Enchantment> h = ench(w); if (h == null) continue; int have = e.getLevel(h); if (have > 0 && (!(w instanceof EnchLevel el) || have >= el.level())) return true; }
        return false;
    }

    public static void register() {
        Props.defPriority("enchantments", o -> { ItemEnchantments e = of(o); if (e == null) return null; List<Object> out = new ArrayList<>(); e.entrySet().forEach(x -> out.add(new EnchLevel(x.getKey(), x.getIntValue()))); return out; }, null);
        Props.defPriority("enchantment level|enchantment levels", o -> o instanceof EnchLevel e ? (Object) (double) e.level() : null, null);
        Props.defPriority("enchantment", o -> o instanceof EnchLevel e ? e.enchantment() : null, null);
        Props.defPriority("max enchantment level|maximum enchantment level|max enchant level|maximum enchant level", o -> { var h = ench(o); return h == null ? null : (Object) (double) h.value().getMaxLevel(); }, null);
        Props.defPriority("min enchantment level|minimum enchantment level|starting enchantment level|min enchant level|starting enchant level", o -> { var h = ench(o); return h == null ? null : (Object) (double) h.value().getMinLevel(); }, null);
        cond("%itemtypes% (is|are) enchanted [with %-enchantmenttypes%]", (c, a) -> { List<Object> w = a[1] == null ? List.of() : a[1].all(c); List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (!enchanted(o, w)) return false; return true; });
        cond("%itemtypes% (isn't|is not|aren't|are not) enchanted [with %-enchantmenttypes%]", (c, a) -> { List<Object> w = a[1] == null ? List.of() : a[1].all(c); List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (enchanted(o, w)) return false; return true; });
    }
}
