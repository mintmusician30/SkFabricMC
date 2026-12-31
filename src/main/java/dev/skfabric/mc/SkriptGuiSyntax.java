package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.*;

/**
 * Skript GUI sections used by community scripts (Spiralyfox and others):
 * <pre>
 * create a gui with virtual chest inventory with 1 row named "Title":
 *     make gui slot 4 with paper named "&bInfo" with lore "line one"
 *     make gui slot 6 with diamond named "&aGo":
 *         send "clicked" to player
 * open last created gui to player
 * </pre>
 */
public final class SkriptGuiSyntax {
    private SkriptGuiSyntax() {}

    public static final class Gui {
        final SimpleContainer inv;
        final int rows;
        final String title;
        final Map<Integer, Block> clicks = new HashMap<>();
        Gui(int rows, String title) { this.rows = rows; this.title = title; this.inv = new SimpleContainer(rows * 9); }
    }

    private static final ThreadLocal<Gui> BUILDING = new ThreadLocal<>();
    private static volatile Gui LAST;

    public static void register() {
        BodySections.register("create [a[n]] gui with [virtual] chest inventory with %number% row[s] named %string%", (c, a, body, next) -> {
            int rows = Math.max(1, Math.min(6, (int) Types.toNum(a[0].one(c))));
            Gui gui = new Gui(rows, Mc.str(a[1], c));
            Gui prev = BUILDING.get();
            BUILDING.set(gui);
            try { body.run(c, () -> { }); } finally { if (prev == null) BUILDING.remove(); else BUILDING.set(prev); }
            LAST = gui;
            next.run();
        });
        BodySections.register("make gui slot %objects% with %itemtypes% [named %string%] [with lore %objects%]", (c, a, body, next) -> {
            place(c, a, body);
            next.run();
        });
        Syntax.effect("make gui slot %objects% with %itemtypes% [named %string%] [with lore %objects%]", (c, a) -> place(c, a, null));
        Syntax.expr("last created gui", a -> Expr.fn(c -> LAST));
        Syntax.effect("open last created gui to %players%", (c, a) -> {
            Gui gui = LAST;
            if (gui == null) throw new SkriptException("There is no last created gui");
            open(gui, Mc.players(a[0], c));
        });
    }

    private static void place(Ctx c, Expr[] a, Block click) {
        Gui gui = BUILDING.get();
        if (gui == null) return;
        ItemStack stack = Mc.stackOf(a[1].one(c));
        if (stack.isEmpty()) return;
        if (a[2] != null) stack.set(DataComponents.CUSTOM_NAME, Mc.text(Mc.str(a[2], c)));
        if (a[3] != null) {
            List<Component> lines = new ArrayList<>();
            for (Object o : a[3].all(c)) for (String line : Types.str(o).split("\n", -1)) lines.add(Mc.text(line));
            stack.set(DataComponents.LORE, new ItemLore(lines));
        }
        for (Object o : a[0].all(c)) {
            int slot = (int) Types.toNum(o);
            if (slot < 0 || slot >= gui.rows * 9) continue;
            gui.inv.setItem(slot, stack.copy());
            if (click != null) gui.clicks.put(slot, click);
        }
    }

    /** Opens a built GUI for the given players and remembers which menu belongs to which GUI. */
    public static void open(Gui gui, List<ServerPlayer> players) {
        McExprs.TITLES.put(gui.inv, gui.title);
        for (ServerPlayer p : players) {
            McEffects.openChest(p, gui.inv, gui.rows, Mc.text(gui.title));
            AbstractContainerMenu menu = p.containerMenu;
            if (menu != null) McEffects.MENU_GUIS.put(menu, gui);
        }
    }

    /** Cancels the click on a script GUI and runs the clicked slot's section, if it has one. */
    public static boolean handleClick(AbstractContainerMenu menu, int slot, ServerPlayer p) {
        Gui gui = McEffects.MENU_GUIS.get(menu);
        if (gui == null) return false;
        Block block = gui.clicks.get(slot);
        if (block != null) {
            Ctx c = new Ctx();
            c.set("player", p).set("slot", (double) slot).set("inventory", menu).set("title", gui.title).set("world", Mc.lvl(p));
            try {
                block.run(c, () -> { });
            } catch (RuntimeException e) {
                Bus.error("[gui] click slot " + slot + ": " + e.getMessage(), e);
            }
        }
        return true;
    }
}
