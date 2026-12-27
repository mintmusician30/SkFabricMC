package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

import static dev.skfabric.engine.Syntax.condDetailed;
import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.Syntax.expr;

/**
 * Pumpkin syntax: exact catalog variants backed by vanilla item components.
 * This is deliberately small: only semantics that can be implemented directly
 * and without inventing Bukkit/Paper APIs are registered here.
 */
public final class PumpkinItemSyntax {
    private PumpkinItemSyntax() {}

    public static void register() {
        dev.skfabric.engine.PumpkinEventAliases.register();
        // Catalog record 018: whole-tooltip and additional-tooltip visibility.
        effectDetailed("(show|reveal|:hide) %itemtypes%'[s] [entire|:additional] tool[ ]tip",
                PumpkinItemSyntax::setTooltip);
        effectDetailed("(show|reveal|:hide) [the] [entire|:additional] tool[ ]tip of %itemtypes%",
                PumpkinItemSyntax::setTooltip);

        // Catalog record 156: both word orders and positive/negative predicates.
        condDetailed("[the] [entire|:additional] tool[ ]tip[s] of %itemtypes% (is|are) (:shown|hidden)",
                PumpkinItemSyntax::tooltipCondition);
        condDetailed("[the] [entire|:additional] tool[ ]tip[s] of %itemtypes% (isn't|is not|aren't|are not) (:shown|hidden)",
                PumpkinItemSyntax::tooltipCondition);
        condDetailed("%itemtypes%'[s] [entire|:additional] tool[ ]tip[s] (is|are) (:shown|hidden)",
                PumpkinItemSyntax::tooltipCondition);
        condDetailed("%itemtypes%'[s] [entire|:additional] tool[ ]tip[s] (isn't|is not|aren't|are not) (:shown|hidden)",
                PumpkinItemSyntax::tooltipCondition);

        // Catalog record 305 is an EXPRESSION: return a modified copy of the item type.
        // Separate positive/negative forms make the requested operation unambiguous.
        // Catalog record 265: items with / without the whole or the additional tooltip (copies; the originals are untouched).
        expr("%itemtypes% with [entire] tool[ ]tip[s]", a -> Expr.fn(c -> tooltipCopies(a[0].all(c), false, false)));
        expr("%itemtypes% without [entire] tool[ ]tip[s]", a -> Expr.fn(c -> tooltipCopies(a[0].all(c), true, false)));
        expr("%itemtypes% with additional tool[ ]tip[s]", a -> Expr.fn(c -> tooltipCopies(a[0].all(c), false, true)));
        expr("%itemtypes% without additional tool[ ]tip[s]", a -> Expr.fn(c -> tooltipCopies(a[0].all(c), true, true)));
        expr("%itemtype% with fire resistance", a -> Expr.fn(c -> fireResistanceItem(a, c, true)));
        expr("%itemtype% without fire resistance", a -> Expr.fn(c -> fireResistanceItem(a, c, false)));
        expr("fire resistant %itemtype%", a -> Expr.fn(c -> fireResistanceItem(a, c, true)));
    }

    private static void setTooltip(Ctx c, Expr[] args, String source) {
        boolean hide = !(source.toLowerCase(Locale.ROOT).startsWith("show")
                || source.toLowerCase(Locale.ROOT).startsWith("reveal"));
        boolean additional = source.toLowerCase(Locale.ROOT).contains("additional");
        for (Object value : args[0].all(c)) {
            ItemStack stack = Mc.liveStack(value, "Hiding or showing a tooltip");   // must edit the real item, not a copy
            Mc.setTooltipHidden(stack, hide, additional);
        }
    }

    private static boolean tooltipCondition(Ctx c, Expr[] args, String source) {
        String lower = source.toLowerCase(Locale.ROOT);
        boolean expectedHidden = lower.contains("hidden");
        boolean negate = lower.contains("isn't") || lower.contains("is not")
                || lower.contains("aren't") || lower.contains("are not");
        boolean additional = lower.contains("additional");
        List<Object> values = args[0].all(c);
        if (values.isEmpty()) return false;
        for (Object value : values) {
            ItemStack stack = Mc.stackOf(value);
            if (stack.isEmpty()) return false;
            boolean hidden = Mc.tooltipHidden(stack, additional);
            if ((hidden == expectedHidden) == negate) return false;
        }
        return true;
    }

    private static List<Object> tooltipCopies(List<Object> items, boolean hide, boolean additional) {
        List<Object> out = new java.util.ArrayList<>();
        for (Object value : items) {
            ItemStack copy = Mc.stackOf(value).copy();
            if (copy.isEmpty()) continue;
            Mc.setTooltipHidden(copy, hide, additional);
            out.add(copy);
        }
        return out;
    }

    private static ItemStack fireResistanceItem(Expr[] args, Ctx c, boolean resistant) {
        ItemStack original = Mc.stackOf(args[0].one(c));
        if (original.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = original.copy();
        Mc.setFireResistant(result, resistant);
        return result;
    }

}
