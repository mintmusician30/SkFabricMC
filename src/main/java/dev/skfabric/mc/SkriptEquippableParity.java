package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/**
 * Equippable item components. A {@link Box} holds an editable copy so effects like "make X dispensable" change the value the
 * script variable refers to; "equippable component of item" reads it and setting it writes it back to the item.
 */
public final class SkriptEquippableParity {
    private SkriptEquippableParity() {}

    /** Mutable wrapper around the immutable Equippable record. */
    public static final class Box {
        Equippable value;
        Box(Equippable v) { value = v; }
        void edit(UnaryOperator<Equippable> f) { value = f.apply(value); }
        @Override public String toString() { return "equippable component(" + value.slot().getName() + ")"; }
    }

    private static Equippable with(Equippable e, Boolean dispensable, Boolean swappable, Boolean damageOnHurt, Boolean equipOnInteract, Boolean canBeSheared) {
        return new Equippable(e.slot(), e.equipSound(), e.assetId(), e.cameraOverlay(), e.allowedEntities(),
                dispensable != null ? dispensable : e.dispensable(), swappable != null ? swappable : e.swappable(),
                damageOnHurt != null ? damageOnHurt : e.damageOnHurt(), equipOnInteract != null ? equipOnInteract : e.equipOnInteract(),
                canBeSheared != null ? canBeSheared : e.canBeSheared(), e.shearingSound());
    }
    private static void set(Expr boxes, Ctx c, Boolean disp, Boolean swap, Boolean hurt, Boolean equip, Boolean shear) {
        for (Object o : boxes.all(c)) if (o instanceof Box b) b.edit(e -> with(e, disp, swap, hurt, equip, shear));
    }
    private static void cond1(String pattern, Predicate<Equippable> f) {
        cond(pattern, (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof Box b && f.test(b.value))) return false; return !l.isEmpty(); });
    }

    public static void register() {
        expr("(a|an) (blank|empty) equippable component", a -> Expr.fn(c -> new Box(Equippable.builder(EquipmentSlot.HEAD).build())));
        add("equippable component|equippable", o -> o instanceof ItemStack s && s.get(DataComponents.EQUIPPABLE) != null ? new Box(s.get(DataComponents.EQUIPPABLE)) : null,
                (o, v) -> { if (o instanceof ItemStack s) { if (v instanceof Box b) s.set(DataComponents.EQUIPPABLE, b.value); else if (v == null) s.remove(DataComponents.EQUIPPABLE); } });

        String inj = "(on [wearer['s]] injury|when [[the] wearer [is]] (hurt|injured|damaged))";
        // dispensable
        effect("allow %equippablecomponents% to be dispensed", (c, a) -> set(a[0], c, true, null, null, null, null));
        effect("let %equippablecomponents% be dispensed", (c, a) -> set(a[0], c, true, null, null, null, null));
        effect("make %equippablecomponents% dispensable", (c, a) -> set(a[0], c, true, null, null, null, null));
        effect("(block|prevent|disallow) %equippablecomponents% from being dispensed", (c, a) -> set(a[0], c, false, null, null, null, null));
        effect("make %equippablecomponents% not dispensable", (c, a) -> set(a[0], c, false, null, null, null, null));
        // equipped onto entities
        effect("allow %equippablecomponents% to be equipped on[to] entities", (c, a) -> set(a[0], c, null, null, null, true, null));
        effect("let %equippablecomponents% be equipped on[to] entities", (c, a) -> set(a[0], c, null, null, null, true, null));
        effect("make %equippablecomponents% equippable on[to] entities", (c, a) -> set(a[0], c, null, null, null, true, null));
        effect("(block|prevent|disallow) %equippablecomponents% from being equipped on[to] entities", (c, a) -> set(a[0], c, null, null, null, false, null));
        effect("make %equippablecomponents% not equippable on[to] entities", (c, a) -> set(a[0], c, null, null, null, false, null));
        // swapping equipment on right click
        effect("(allow|force) %equippablecomponents% to swap equipment [on right click|when right clicked]", (c, a) -> set(a[0], c, null, true, null, null, null));
        effect("(make|let) %equippablecomponents% swap equipment [on right click|when right clicked]", (c, a) -> set(a[0], c, null, true, null, null, null));
        effect("(block|prevent|disallow) %equippablecomponents% from swapping equipment [on right click|when right clicked]", (c, a) -> set(a[0], c, null, false, null, null, null));
        effect("make %equippablecomponents% not swap equipment [on right click|when right clicked]", (c, a) -> set(a[0], c, null, false, null, null, null));
        // durability loss when the wearer is hurt
        effect("(allow|force) %equippablecomponents% to (lose durability|be damaged) " + inj, (c, a) -> set(a[0], c, null, null, true, null, null));
        effect("(make|let) %equippablecomponents% (lose durability|be damaged) " + inj, (c, a) -> set(a[0], c, null, null, true, null, null));
        effect("make %equippablecomponents% not (lose durability|be damaged) " + inj, (c, a) -> set(a[0], c, null, null, false, null, null));
        effect("(disallow|prevent) %equippablecomponents% from (lose durability|being damaged) " + inj, (c, a) -> set(a[0], c, null, null, false, null, null));
        // shearing the item off entities
        effect("allow %equippablecomponents% to be sheared off [of entities]", (c, a) -> set(a[0], c, null, null, null, null, true));
        effect("(disallow|prevent) %equippablecomponents% from being sheared off [of entities]", (c, a) -> set(a[0], c, null, null, null, null, false));

        cond1("%equippablecomponents% will (lose durability|be damaged) " + inj, Equippable::damageOnHurt);
        cond1("%equippablecomponents% (is|are) dispensable", Equippable::dispensable);
        cond1("%equippablecomponents% (is|are) equippable on[to] entities", Equippable::equipOnInteract);
        cond1("%equippablecomponents% (will|do|does) swap equipment [on right click|when right clicked]", Equippable::swappable);
        cond1("%equippablecomponents% (is|are) sheared off [of entities]", Equippable::canBeSheared);
    }
}
