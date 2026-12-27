package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.IpBanListEntry;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.*;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Gap-list syntax, part 3: IP bans, lore lines and enchantment levels on items. */
public final class GapListSyntaxPart3 {
    private GapListSyntaxPart3() {}

    private static void ipBan(Expr[] a, Ctx c, boolean kick) {
        String reason = a[1] == null ? "Banned by an operator." : Types.str(a[1].one(c));
        for (ServerPlayer p : Mc.players(a[0], c)) {
            String ip = p.getIpAddress();
            if (ip != null) Mc.server.getPlayerList().getIpBans().add(new IpBanListEntry(ip, new Date(), "Skript", null, reason));
            if (kick) p.connection.disconnect(Mc.text(reason));
        }
    }
    private static void ipUnban(Expr[] a, Ctx c) {
        for (ServerPlayer p : Mc.players(a[0], c)) { String ip = p.getIpAddress(); if (ip != null) Mc.server.getPlayerList().getIpBans().remove(ip); }
    }

    /** Items as live stacks; values that are not stacks yet (an item literal in a variable) are converted and written back by {@link #store}. */
    static List<ItemStack> stacks(Expr item, Ctx c, boolean[] converted) {
        List<ItemStack> out = new ArrayList<>();
        for (Object o : item.all(c)) {
            if (o instanceof ItemStack s) { out.add(s); continue; }
            try { ItemStack s = Mc.stackOf(o).copy(); converted[0] = true; out.add(s); } catch (RuntimeException ignored) { }
        }
        return out;
    }
    static void store(Expr item, Ctx c, boolean[] converted, List<ItemStack> list) {
        if (converted[0] && item.changeable()) item.change(c, Expr.Mode.SET, new ArrayList<Object>(list));
    }

    /** One lore line of an item: readable, settable and deletable. */
    private static Expr loreLine(Expr item, Expr line) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>();
                int i = (int) Types.toNum(line.one(c)) - 1;
                for (ItemStack s : stacks(item, c, new boolean[1])) {
                    ItemLore l = s.get(DataComponents.LORE);
                    if (l != null && i >= 0 && i < l.lines().size()) out.add(l.lines().get(i).getString());
                }
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                int i = (int) Types.toNum(line.one(c)) - 1;
                if (i < 0) throw new SkriptException("Lore lines start at 1");
                boolean[] conv = new boolean[1]; List<ItemStack> list = stacks(item, c, conv);
                for (ItemStack s : list) {
                    ItemLore old = s.get(DataComponents.LORE);
                    List<Component> lines = new ArrayList<>(old == null ? List.of() : old.lines());
                    if (m == Mode.DELETE) { if (i < lines.size()) lines.set(i, Component.empty()); }
                    else {
                        while (lines.size() <= i) lines.add(Component.empty());
                        lines.set(i, Mc.text(v.isEmpty() ? "" : Types.str(v.get(0))));
                    }
                    s.set(DataComponents.LORE, new ItemLore(lines));
                }
                store(item, c, conv, list);
            }
        };
    }

    private static Expr enchLevel(Expr ench, Expr item) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>();
                for (Object e : ench.all(c)) for (ItemStack s : stacks(item, c, new boolean[1]))
                    if (e instanceof Holder<?> h) out.add((double) EnchantmentHelper.getItemEnchantmentLevel(cast(h), s));
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                boolean[] conv = new boolean[1]; List<ItemStack> list = stacks(item, c, conv);
                for (Object e : ench.all(c)) for (ItemStack s : list) if (e instanceof Holder<?> h) {
                    Holder<Enchantment> hh = cast(h);
                    int cur = EnchantmentHelper.getItemEnchantmentLevel(hh, s), n = v.isEmpty() ? 0 : (int) Types.toNum(v.get(0));
                    int target = switch (m) { case SET -> n; case ADD -> cur + n; case REMOVE -> cur - n; case DELETE -> 0; };
                    EnchantmentHelper.updateEnchantments(s, mut -> mut.set(hh, Math.max(0, Math.min(255, target))));
                }
                store(item, c, conv, list);
            }
        };
    }
    @SuppressWarnings("unchecked") private static Holder<Enchantment> cast(Holder<?> h) { return (Holder<Enchantment>) h; }

    public static void register() {
        String why = "[ (by reason of|because [of]|on account of|due to) %string%]";
        effect("IP(-| )ban %players%" + why, (c, a) -> ipBan(a, c, false));
        effect("IP(-| )ban and kick %players%" + why, (c, a) -> ipBan(a, c, true));
        effect("ban %players% by IP" + why, (c, a) -> ipBan(a, c, false));
        effect("ban and kick %players% by IP" + why, (c, a) -> ipBan(a, c, true));
        effect("(IP(-| )unban|un[-]IP[-]ban) %players%", (c, a) -> ipUnban(a, c));
        effect("unban %players% by IP", (c, a) -> ipUnban(a, c));

        expr("line %number% of %itemtype%'[s] lore", a -> loreLine(a[1], a[0]));
        expr("[the] line %number% of [the] lore of %itemtype%", a -> loreLine(a[1], a[0]));
        expr("[the] %number%(st|nd|rd|th) line of %itemtype%'[s] lore", a -> loreLine(a[1], a[0]));
        expr("[the] %number%(st|nd|rd|th) line of [the] lore of %itemtype%", a -> loreLine(a[1], a[0]));

        expr("%itemtypes%'[s] %enchantments% [enchant[ment]] level[s]", a -> enchLevel(a[1], a[0]));
        expr("%itemtypes%'[s] [enchant[ment]] level[s] of %enchantments%", a -> enchLevel(a[1], a[0]));
        expr("[the] %enchantments% [enchant[ment]] level[s] (on|of) %itemtypes%", a -> enchLevel(a[0], a[1]));
        expr("[the] [enchant[ment]] level[s] of %enchantments% (on|of) %itemtypes%", a -> enchLevel(a[0], a[1]));
    }
}
